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
