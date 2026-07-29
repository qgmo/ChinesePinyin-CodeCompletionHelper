package com.github.tuchg.nonasciicodecompletionhelper.spelling

import com.github.tuchg.nonasciicodecompletionhelper.config.PluginSettingsState
import java.io.File
import kotlin.collections.ArrayList

fun convertRIMEDict(yamlPath: String = "") {
    yamlPath.takeIf { it.isNotEmpty() } ?: return

    val lastDict = PluginSettingsState.instance.dict
    lastDict.clear()

    File(yamlPath).readLines(
        Charsets.UTF_8
    ).map { it.trim().split("\t") }.forEach {row->
        if (row.size <= 1 || row[0].length != 1) return@forEach

        val key = row[0][0].toString()
        if (lastDict.containsKey(key)) {
            lastDict[key]!!.add(row[1])
        } else {
            lastDict[key] = arrayListOf(row[1])
        }
    }
    // 码表已变化，旧拼写缓存作废
    清空拼写缓存()
}

fun 自定义拼写(dict: MutableMap<String, ArrayList<String>>, c: String, caseType: CaseType): Array<String> =
    dict[c]?.flatMap { 展开辅助码(it) }?.map { s ->
        when (caseType) {
            CaseType.FIRST_UP_CASE -> {
                s.replaceFirst(s[0], s[0].uppercaseChar())
            }

            else -> {
                s.lowercase()
            }
        }
    }?.toTypedArray()
        ?: arrayOf(c)

/**
 * RIME 码表的码常带辅助码，如小鹤双拼加辅助码方案的 `ge[mk`（双拼[辅助码）。
 * 原实现整码入库，导致双拼输入与注音都被辅助码污染。
 * 此处展开为两个读音：纯双拼（ge）与 双拼+辅助码（gemk），两种输入习惯都可命中。
 */
internal fun 展开辅助码(raw: String): List<String> {
    val cut = raw.indexOf('[')
    if (cut < 0) return listOf(raw)
    val base = raw.substring(0, cut)
    if (base.isEmpty()) return listOf(raw)
    val aux = raw.substring(cut + 1).filter { it.isLetter() }
    return if (aux.isEmpty()) listOf(base) else listOf(base, base + aux)
}