import com.github.tuchg.nonasciicodecompletionhelper.spelling.展开辅助码
import com.github.tuchg.nonasciicodecompletionhelper.utils.匹配拼音格
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import pansong291.simplepinyin.Pinyin

/**
 * 拼音格匹配的纯函数测试：读音提供者直接注入 simplepinyin，不依赖 IDE 服务
 */
class PinyinLatticeTests {
    private val 读音 = { c: Char -> Pinyin.getPinyin(c, Pinyin.LOW_CASE) }

    private fun ok(name: String, prefix: String) = assertTrue("$prefix 应命中 $name", 匹配拼音格(name, prefix, 读音))
    private fun no(name: String, prefix: String) = assertFalse("$prefix 不应命中 $name", 匹配拼音格(name, prefix, 读音))

    @Test
    fun `全拼 首字母 混拼`() {
        ok("中文", "zw")
        ok("中文", "zhongwen")
        ok("中文", "zhongw")
        ok("中文", "zwen")
        ok("中文", "zho") // 末段允许读音打一半
    }

    @Test
    fun `多音字任意读音`() {
        ok("调度", "diaodu")
        ok("调度", "tiaodu")
        ok("调度", "dd")
        ok("调度", "td")
    }

    @Test
    fun `乱序与拼凑不再命中`() {
        no("中文", "wz")      // 乱序
        no("中文", "zx")      // 无关字母
        no("中文", "zhowen")  // 半个读音只允许在末段
        no("调度器", "dqd")   // 隔字乱序
    }

    @Test
    fun `双拼辅助码展开`() {
        val 双拼 = mapOf('格' to arrayOf("ge", "gemk"), '文' to arrayOf("wf", "wfwx"), '件' to arrayOf("jm", "jmrn"))
        val 双拼读音 = { c: Char -> 双拼[c] }
        assertTrue(匹配拼音格("格文件", "gewfjm", 双拼读音))       // 纯双拼
        assertTrue(匹配拼音格("格文件", "gemkwfwxjmrn", 双拼读音)) // 双拼+辅助码
        assertTrue(匹配拼音格("格文件", "gwj", 双拼读音))          // 首字母
        assertFalse(匹配拼音格("格文件", "gewfjx", 双拼读音))
        assertEquals(listOf("ge", "gemk"), 展开辅助码("ge[mk"))
        assertEquals(listOf("vi"), 展开辅助码("vi[["))
        assertEquals(listOf("yi"), 展开辅助码("yi"))
    }

    @Test
    fun `任意起点与字面字符`() {
        ok("方块计划刻", "jhk")   // 从中段开始
        ok("取N个", "qng")        // 汉字 + 字面字符混合
        ok("取N个", "qNge")
        no("方块计划刻", "jk")    // 跳字不允许
    }
}
