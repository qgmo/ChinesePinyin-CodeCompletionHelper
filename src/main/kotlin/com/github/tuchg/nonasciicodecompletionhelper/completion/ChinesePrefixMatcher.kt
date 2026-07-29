package com.github.tuchg.nonasciicodecompletionhelper.completion

import com.github.tuchg.nonasciicodecompletionhelper.spelling.单字读音
import com.github.tuchg.nonasciicodecompletionhelper.utils.匹配拼音格
import com.intellij.codeInsight.completion.PlainPrefixMatcher
import com.intellij.codeInsight.completion.PrefixMatcher
import pansong291.simplepinyin.Pinyin

/**
 * 转换中文使之与IDE内提取标识符进行有效识别的关键类
 * @author: tuchg
 * @date: 2021/2/4 13:58
 */
class ChinesePrefixMatcher(prefixMatcher: PrefixMatcher) : PlainPrefixMatcher(prefixMatcher.prefix) {
    private var originalMatcher: PrefixMatcher? = prefixMatcher

    override fun prefixMatches(name: String): Boolean {
//        log.info { "${prefix} - ${name} ${myMatcher.matches(name)}" }
        if (originalMatcher?.prefixMatches(name) == true) {
            return true
        }
        if (Pinyin.hasChinese(name)) {
            // 拼音格匹配（精度修复）：顺序、连续的读音路径匹配，取代字符袋计数
            return 匹配拼音格(name, prefix, ::单字读音)
        }
        return false
    }


    override fun cloneWithPrefix(prefix: String) =
        if (prefix == this.prefix || originalMatcher == null) this else ChinesePrefixMatcher(
            originalMatcher!!.cloneWithPrefix(
                prefix
            )
        )
}
