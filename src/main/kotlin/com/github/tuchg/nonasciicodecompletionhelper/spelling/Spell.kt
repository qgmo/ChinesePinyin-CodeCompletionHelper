package com.github.tuchg.nonasciicodecompletionhelper.spelling

import com.github.tuchg.nonasciicodecompletionhelper.config.PatternType
import com.github.tuchg.nonasciicodecompletionhelper.config.PluginSettingsState
import com.github.tuchg.nonasciicodecompletionhelper.utils.取多音字组合
import pansong291.simplepinyin.Pinyin
import java.util.concurrent.ConcurrentHashMap

enum class CaseType {
    FIRST_UP_CASE,
    LOW_CASE
}

var state: PluginSettingsState? = null

/**
 * 标识符 -> 拼写集 缓存（性能修复）。
 *
 * spellings 是纯函数（对固定的输入模式与码表），而 IDE 每输入一个字符
 * 都会对候选列表中的每个标识符重新求值，原实现每次都重算多音字笛卡尔积。
 * 项目内标识符数量有限，缓存后每个标识符只算一次。
 * 键包含输入模式，切换全拼/自定义时旧键自然失效；自定义码表重载时须调用 [清空拼写缓存]。
 */
private val 拼写缓存 = ConcurrentHashMap<String, Array<String>>()
private const val 缓存上限 = 20000

fun 清空拼写缓存() = 拼写缓存.clear()

fun spellings(text: String, caseType: CaseType): Array<String> {
    if (state == null) {
        state = PluginSettingsState.instance
    }
    val pattern = state!!.inputPattern
    val key = "${pattern.ordinal}:${caseType.ordinal}:$text"
    拼写缓存[key]?.let { return it }

    val result = when (pattern) {
        PatternType.全拼 -> {
            取多音字组合(text) { Pinyin.toPinyin(it, caseType.ordinal) }
        }

        else -> {
            取多音字组合(text) { 自定义拼写(state!!.dict, it.toString(), caseType) }
        }
    }

    if (拼写缓存.size >= 缓存上限) {
        拼写缓存.clear()
    }
    拼写缓存[key] = result
    return result
}
