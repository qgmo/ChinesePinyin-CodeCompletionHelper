package com.github.tuchg.nonasciicodecompletionhelper.utils

/**
 * @param 要加引号 true 为标识符，写作 «名字»；false 为 syntax / macro 等登记的中文词，直接写
 */
data class Lean中文名(val 文本: String, val 要加引号: Boolean)

private val 带引号的名字 = Regex("«([^«»\\r\\n]+)»")
private val 语法声明 = Regex("(?m)^\\s*(?:scoped\\s+|local\\s+)?(?:syntax|macro|elab|notation|infix[lr]?|prefix|postfix)\\b.*$")
private val 字符串 = Regex("\"([^\"\\r\\n]*)\"")
private val 含汉字 = Regex("\\p{IsHan}")
private val 纯中文词 = Regex("[\\p{IsHan}\\w]+")
private val 导入语句 = Regex("(?m)^\\s*(?:public\\s+)?(?:meta\\s+)?import\\s+(?:all\\s+)?([\\w.]+)")
private val 行注释 = Regex("--[^\\r\\n]*")
private val 块注释 = Regex("/-[\\s\\S]*?-/")

/** 收集源码中出现过的中文标识符，以及用 syntax / macro 等登记的中文词 */
fun 提取Lean中文名(源码: CharSequence): Set<Lean中文名> {
    // 先去块注释：形如 /-- 说明 -/ 的内容里含有 --，反过来会吃掉结尾
    val 代码 = 源码.replace(块注释, " ").replace(行注释, "")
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
