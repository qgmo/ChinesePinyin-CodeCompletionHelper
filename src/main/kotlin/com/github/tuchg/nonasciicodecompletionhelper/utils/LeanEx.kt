package com.github.tuchg.nonasciicodecompletionhelper.utils

import java.nio.file.Files
import java.nio.file.InvalidPathException
import java.nio.file.Path
import java.util.concurrent.ConcurrentHashMap

/**
 * @param 是标识符 true 为标识符，官方 Lean 里须写作 «名字»；false 为 syntax / macro 等登记的中文词，直接写
 */
data class Lean中文名(val 文本: String, val 是标识符: Boolean)

private val 带引号的名字 = Regex("«([^«»\\r\\n]+)»")
private val 语法声明 = Regex("(?m)^\\s*(?:scoped\\s+|local\\s+)?(?:syntax|macro|elab|notation|infix[lr]?|prefix|postfix)\\b.*$")
private val 字符串 = Regex("\"([^\"\\r\\n]*)\"")
private val 含汉字 = Regex("\\p{IsHan}")
private val 纯中文词 = Regex("[\\p{IsHan}\\w]+")
private val 导入语句 = Regex("(?m)^\\s*(?:public\\s+)?(?:meta\\s+)?import\\s+(?:all\\s+)?([\\w.]+)")
private val 行注释 = Regex("--[^\\r\\n]*")
private val 块注释 = Regex("/-[\\s\\S]*?-/")
private val 字面量 = Regex("\"(?:\\\\.|[^\"\\\\])*\"|'\\p{IsHan}'")

// 与改版 Lean 的 isLetterLike 一致；\p{IsHan} 还含部首、々 等，那些仍然要加引号
private const val 汉字 = "\\x{3007}\\x{3400}-\\x{4dbf}\\x{4e00}-\\x{9fff}\\x{f900}-\\x{faff}\\x{20000}-\\x{3fffd}"
private const val 希腊字母 = "\\x{391}-\\x{39f}\\x{3a1}\\x{3a2}\\x{3a4}-\\x{3a9}\\x{3b1}-\\x{3ba}\\x{3bc}-\\x{3fb}"
private const val 下标 = "\\x{2080}-\\x{2089}\\x{2090}-\\x{209c}"
private const val 裸写规则 = "[A-Za-z_$希腊字母$汉字][A-Za-z0-9_'!?$希腊字母$汉字$下标]*"
private val 裸写名 = Regex(裸写规则)

/** 收集源码中出现过的中文标识符，以及用 syntax / macro 等登记的中文词 */
fun 提取Lean中文名(源码: CharSequence): Set<Lean中文名> {
    // 先去块注释：形如 /-- 说明 -/ 的内容里含有 --，反过来会吃掉结尾
    val 代码 = 去注释(源码)
    val 结果 = LinkedHashSet<Lean中文名>()
    for (m in 带引号的名字.findAll(代码)) {
        if (含汉字.containsMatchIn(m.groupValues[1])) 结果 += Lean中文名(m.groupValues[1], true)
    }
    for (行 in 语法声明.findAll(代码)) {
        for (m in 字符串.findAll(行.value)) {
            val 词 = m.groupValues[1].trim()
            if (纯中文词.matches(词) && 含汉字.containsMatchIn(词)) 结果 += Lean中文名(词, false)
        }
    }
    return 结果
}

fun 提取Lean本地导入(源码: CharSequence): List<String> =
    导入语句.findAll(源码).map { it.groupValues[1] }.toList()

/** 收集源码中不带引号的中文标识符，仅对允许汉字直接作标识符的改版 Lean 有意义 */
fun 提取Lean裸写名(源码: CharSequence): Set<String> {
    val 代码 = 去注释(源码).replace(字面量, " ").replace(带引号的名字, " ")
    return 裸写名.findAll(代码).map { it.value }.filterTo(LinkedHashSet()) { 含汉字.containsMatchIn(it) }
}

/** 在改版 Lean 里不加引号也合法，例如带空格或标点的名字就不行 */
fun 可以裸写(名字: String) = 裸写名.matches(名字)

private fun 去注释(源码: CharSequence) = 源码.replace(块注释, " ").replace(行注释, "")

/** 判断项目所用的 Lean 工具链是否允许汉字直接作标识符（官方版不允许，须写 «名字»） */
object Lean工具链 {
    private const val 标记 = "CJK Unified Ideographs"
    private val 缓存 = ConcurrentHashMap<Path, Pair<Long, Boolean>>()

    /** elan 的安装目录，测试时可替换 */
    internal var elan目录: () -> Path? = {
        try {
            Path.of(System.getenv("ELAN_HOME")?.trim()?.takeIf { it.isNotEmpty() } ?: "${System.getProperty("user.home")}/.elan")
        } catch (e: InvalidPathException) {
            null
        }
    }

    /** @param 名称 lean-toolchain 文件的内容，如 leanprover/lean4:v4.37.1 */
    fun 允许裸写汉字(名称: String): Boolean {
        return try {
            val 目录名 = 名称.trim().replace("/", "--").replace(":", "---")
            if (目录名.isEmpty()) return false
            val 源文件 = elan目录()?.resolve("toolchains/$目录名/src/lean/Init/Meta/Defs.lean") ?: return false
            if (!Files.isRegularFile(源文件)) return false
            val 时间戳 = Files.getLastModifiedTime(源文件).toMillis()
            缓存[源文件]?.let { if (it.first == 时间戳) return it.second }
            Files.readString(源文件).contains(标记).also { 缓存[源文件] = 时间戳 to it }
        } catch (e: Exception) {
            // 读不到就按官方版处理：多加引号总是合法的
            false
        }
    }
}
