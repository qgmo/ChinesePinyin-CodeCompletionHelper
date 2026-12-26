package com.github.tuchg.nonasciicodecompletionhelper.completion.contributors

import com.github.tuchg.nonasciicodecompletionhelper.completion.ChinesePrefixMatcher
import com.github.tuchg.nonasciicodecompletionhelper.utils.Lean中文名
import com.github.tuchg.nonasciicodecompletionhelper.utils.Lean工具链
import com.github.tuchg.nonasciicodecompletionhelper.utils.可以裸写
import com.github.tuchg.nonasciicodecompletionhelper.utils.提取Lean中文名
import com.github.tuchg.nonasciicodecompletionhelper.utils.提取Lean本地导入
import com.github.tuchg.nonasciicodecompletionhelper.utils.提取Lean裸写名
import com.intellij.codeInsight.completion.CompletionContributor
import com.intellij.codeInsight.completion.CompletionParameters
import com.intellij.codeInsight.completion.CompletionResultSet
import com.intellij.codeInsight.completion.PlainPrefixMatcher
import com.intellij.codeInsight.completion.PrioritizedLookupElement
import com.intellij.codeInsight.lookup.LookupElementBuilder
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.vfs.VfsUtilCore
import com.intellij.openapi.vfs.VirtualFile
import java.util.concurrent.ConcurrentHashMap

/**
 * Lean 4 的中文名补全。
 *
 * Lean 语言服务器会先按已输入的字母过滤候选，输入拼音时根本不会返回中文名，
 * 所以这里直接从源码里收集：当前文件，以及它（递归）导入的本项目文件。
 * Mathlib 等依赖不在项目根目录下，自然不会被扫描。
 *
 * 官方 Lean 的中文名必须写成 «名字»；若项目的工具链允许汉字直接作标识符，则不加引号。
 */
class LeanChineseCompletionContributor : CompletionContributor() {

    private class 缓存项(val 时间戳: Long, val 名字: Set<Lean中文名>, val 裸写名: Set<String>, val 导入: List<String>)

    private val 缓存 = ConcurrentHashMap<String, 缓存项>()

    override fun fillCompletionVariants(parameters: CompletionParameters, result: CompletionResultSet) {
        val file = parameters.originalFile.virtualFile ?: return
        if (file.extension != "lean") return

        // 自己从文档里取前缀：不同 Lean 插件的词法规则不一样，不能依赖 PSI
        val text = parameters.editor.document.charsSequence
        val offset = parameters.offset
        var start = offset
        while (start > 0 && 是名字字符(text[start - 1])) start--
        if (start == offset) return
        val prefix = text.subSequence(start, offset).toString()
        val 左边已有引号 = start > 0 && text[start - 1] == '«'
        val 右边已有引号 = offset < text.length && text[offset] == '»'

        val resultSet = result.withPrefixMatcher(ChinesePrefixMatcher(PlainPrefixMatcher(prefix)))
        val 根目录 = 找项目根目录(file)
        val 允许裸写 = 根目录?.findChild("lean-toolchain")?.let { Lean工具链.允许裸写汉字(VfsUtilCore.loadText(it)) } ?: false
        // 正在输入的半截词不算名字
        val 其余文本 = text.subSequence(0, start).toString() + " " + text.subSequence(offset, text.length)
        val 全部 = 收集(file, 其余文本, 根目录, 允许裸写)
        val 登记的词 = 全部.filterNot { it.是标识符 }.mapTo(hashSetOf()) { it.文本 }
        for (名 in 全部) {
            ProgressManager.checkCanceled()
            // 引号里只能是标识符；引号外两者都可以
            if (左边已有引号 && !名.是标识符) continue
            val 插入文本 = when {
                !名.是标识符 -> 名.文本
                // 与登记的词同名时，不加引号会被当成那个词
                允许裸写 && !左边已有引号 && 名.文本 !in 登记的词 && 可以裸写(名.文本) -> 名.文本
                左边已有引号 && 右边已有引号 -> 名.文本
                左边已有引号 -> "${名.文本}»"
                else -> "«${名.文本}»"
            }
            // 拼音由 ChineseCompletionContributor 统一附加，这里不重复显示
            val 元素 = LookupElementBuilder.create(插入文本)
                .withTypeText(if (名.是标识符) "Lean" else "Lean 关键词")
            resultSet.addElement(PrioritizedLookupElement.withPriority(元素, 1000.0))
        }
        // 前缀变长只会让候选变少，IDE 自己过滤即可。
        // 不要用 restartCompletionOnAnyPrefixChange：那会让每次按键都重新查询 Lean 语言服务器（一次可返回数千条）
        resultSet.restartCompletionWhenNothingMatches()
    }

    private fun 是名字字符(c: Char) = Character.isLetterOrDigit(c) || c == '_' || c == '\''

    private fun 收集(当前文件: VirtualFile, 当前文本: CharSequence, 根目录: VirtualFile?, 允许裸写: Boolean): Set<Lean中文名> {
        val 全部 = LinkedHashSet(提取Lean中文名(当前文本))
        if (根目录 == null) return 全部
        val 裸写名 = LinkedHashSet<String>()
        if (允许裸写) 裸写名 += 提取Lean裸写名(当前文本)
        val 看过 = hashSetOf(当前文件.path)
        val 待处理 = ArrayDeque(提取Lean本地导入(当前文本))
        while (待处理.isNotEmpty()) {
            ProgressManager.checkCanceled()
            val 模块 = 待处理.removeFirst()
            val f = 根目录.findFileByRelativePath(模块.replace('.', '/') + ".lean") ?: continue
            if (!看过.add(f.path)) continue
            val 项 = 读取(f)
            全部 += 项.名字
            if (允许裸写) 裸写名 += 项.裸写名
            待处理 += 项.导入
        }
        // 用到中文策略的地方看起来也像裸写的名字，要排除
        val 登记的词 = 全部.filterNot { it.是标识符 }.mapTo(hashSetOf()) { it.文本 }
        裸写名.filterNot { it in 登记的词 }.mapTo(全部) { Lean中文名(it, true) }
        return 全部
    }

    private fun 找项目根目录(file: VirtualFile): VirtualFile? {
        var dir = file.parent
        while (dir != null) {
            if (dir.findChild("lean-toolchain") != null) return dir
            dir = dir.parent
        }
        return null
    }

    private fun 读取(f: VirtualFile): 缓存项 {
        // 已打开的文件读编辑器里的内容，未保存的新名字也能补全
        val 文档 = FileDocumentManager.getInstance().getCachedDocument(f)
        val 时间戳 = 文档?.modificationStamp ?: f.modificationStamp
        缓存[f.path]?.let { if (it.时间戳 == 时间戳) return it }
        val 文本 = 文档?.charsSequence ?: VfsUtilCore.loadText(f)
        return 缓存项(时间戳, 提取Lean中文名(文本), 提取Lean裸写名(文本), 提取Lean本地导入(文本)).also { 缓存[f.path] = it }
    }
}
