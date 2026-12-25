package com.github.tuchg.nonasciicodecompletionhelper.completion.contributors

import com.github.tuchg.nonasciicodecompletionhelper.completion.ChinesePrefixMatcher
import com.github.tuchg.nonasciicodecompletionhelper.spelling.CaseType
import com.github.tuchg.nonasciicodecompletionhelper.spelling.spellings
import com.github.tuchg.nonasciicodecompletionhelper.utils.Lean中文名
import com.github.tuchg.nonasciicodecompletionhelper.utils.提取Lean中文名
import com.github.tuchg.nonasciicodecompletionhelper.utils.提取Lean本地导入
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
 */
class LeanChineseCompletionContributor : CompletionContributor() {

    private class 缓存项(val 时间戳: Long, val 名字: Set<Lean中文名>, val 导入: List<String>)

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
        for (名 in 收集(file, text)) {
            ProgressManager.checkCanceled()
            // 引号里只能是标识符；引号外两者都可以
            if (左边已有引号 && !名.要加引号) continue
            val 插入文本 = when {
                !名.要加引号 -> 名.文本
                左边已有引号 && 右边已有引号 -> 名.文本
                左边已有引号 -> "${名.文本}»"
                else -> "«${名.文本}»"
            }
            val 拼音 = spellings(名.文本, CaseType.FIRST_UP_CASE).firstOrNull() ?: ""
            val 元素 = LookupElementBuilder.create(插入文本)
                .withPresentableText(名.文本)
                .withTailText("【$拼音】", true)
                .withTypeText(if (名.要加引号) "Lean" else "Lean 关键词")
            resultSet.addElement(PrioritizedLookupElement.withPriority(元素, 1000.0))
        }
        // 前缀变长只会让候选变少，IDE 自己过滤即可。
        // 不要用 restartCompletionOnAnyPrefixChange：那会让每次按键都重新查询 Lean 语言服务器（一次可返回数千条）
        resultSet.restartCompletionWhenNothingMatches()
    }

    private fun 是名字字符(c: Char) = Character.isLetterOrDigit(c) || c == '_' || c == '\''

    private fun 收集(当前文件: VirtualFile, 当前文本: CharSequence): Set<Lean中文名> {
        val 全部 = LinkedHashSet(提取Lean中文名(当前文本))
        val 根目录 = 找项目根目录(当前文件) ?: return 全部
        val 看过 = hashSetOf(当前文件.path)
        val 待处理 = ArrayDeque(提取Lean本地导入(当前文本))
        while (待处理.isNotEmpty()) {
            ProgressManager.checkCanceled()
            val 模块 = 待处理.removeFirst()
            val f = 根目录.findFileByRelativePath(模块.replace('.', '/') + ".lean") ?: continue
            if (!看过.add(f.path)) continue
            val 项 = 读取(f)
            全部 += 项.名字
            待处理 += 项.导入
        }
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
        return 缓存项(时间戳, 提取Lean中文名(文本), 提取Lean本地导入(文本)).also { 缓存[f.path] = it }
    }
}
