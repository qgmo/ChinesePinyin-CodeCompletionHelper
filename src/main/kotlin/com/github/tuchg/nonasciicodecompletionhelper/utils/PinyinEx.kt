package com.github.tuchg.nonasciicodecompletionhelper.utils

/**
 * 多音字组合的规模上限：超过该值后，剩余字符只取首个读音，
 * 防止长标识符 + 多音字导致笛卡尔积爆炸（性能修复）
 */
private const val 组合上限 = 128

/**
 * 获取多音字组合 (笛卡尔积)
 *
 * @param 词组   输入字符串
 * @param 拼写   拼写函数，用于封装调用
 * @return 多音字拼接的结果数组
 * @Author tuchg
 */
fun 取多音字组合(词组: String, 拼写: (word: Char) -> Array<String>): Array<String> {
    var acc: List<String> = listOf("")
    for (单字 in 词组) {
        val 读音 = 拼写(单字)
        acc = if (读音.size <= 1 || acc.size * 读音.size > 组合上限) {
            acc.map { it + 读音[0] }
        } else {
            acc.flatMap { a -> 读音.map { b -> a + b } }
        }
    }
    return acc.toTypedArray()
}

/**
 * 计算字符串内包含需要的字符的数量（origin 中每个位置至多计一次）
 *
 * 线程安全修复：状态全部为局部变量。原实现使用共享的顶层 MutableSet，
 * 补全在多线程下并发调用会互相踩踏导致计数错误甚至集合损坏。
 *
 * @param origin 文本串
 * @param needed 模式串
 */
fun countContainsSomeChar(origin: String, needed: String): Int {
    if (needed.isEmpty() || origin.isEmpty()) return 0
    val used = BooleanArray(origin.length)
    var count = 0
    for (c in needed) {
        var idx = origin.indexOf(c)
        while (idx != -1 && used[idx]) {
            idx = origin.indexOf(c, idx + 1)
        }
        if (idx != -1) {
            used[idx] = true
            count++
        }
    }
    return count
}

/**
 * 拼音格匹配（精度修复）：把标识符视为"每字一列候选读音"的格，
 * 判断输入能否作为某条路径的连续拼接被消耗掉。
 *
 * 规则（与常见输入法一致）：
 * - 每个汉字可消耗其任一读音的「完整拼音」或「首字母」；
 * - 输入末段允许停在某个读音中间（正在输入中的字）；
 * - 非中文字符按字面匹配（忽略大小写）；
 * - 匹配可从标识符任意字符处开始（保持原有 contains 语义）。
 *
 * 取代旧的"字符袋"计数匹配：后者对输入字符不要求顺序与连续，
 * 会放行大量不相干候选。本函数零物化，不展开多音字笛卡尔积。
 *
 * @param 读音 每字符的读音表提供者，非中文字符返回 null（可注入便于测试）
 */
fun 匹配拼音格(name: String, prefix: String, 读音: (Char) -> Array<String>?): Boolean {
    if (prefix.isEmpty()) return true
    val p = prefix.lowercase()
    for (start in name.indices) {
        if (格匹配自(name, start, p, 0, 读音)) return true
    }
    return false
}

private fun 格匹配自(name: String, i: Int, p: String, j: Int, 读音: (Char) -> Array<String>?): Boolean {
    if (j == p.length) return true
    if (i == name.length) return false
    val c = name[i]
    val rs = 读音(c) ?: return c.lowercaseChar() == p[j] && 格匹配自(name, i + 1, p, j + 1, 读音)
    val rest = p.length - j
    for (r in rs) {
        if (r.isEmpty()) continue
        // 末段：剩余输入是该读音的前缀（含首字母、半个读音、完整读音）
        if (r.length >= rest && r.regionMatches(0, p, j, rest)) return true
        // 完整读音后继续下一个字
        if (r.length < rest && p.regionMatches(j, r, 0, r.length) && 格匹配自(name, i + 1, p, j + r.length, 读音)) return true
        // 仅首字母后继续下一个字
        if (p[j] == r[0] && 格匹配自(name, i + 1, p, j + 1, 读音)) return true
    }
    return false
}
