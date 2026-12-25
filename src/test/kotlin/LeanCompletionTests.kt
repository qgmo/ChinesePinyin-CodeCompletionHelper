import com.github.tuchg.nonasciicodecompletionhelper.utils.提取Lean中文名
import com.intellij.codeInsight.lookup.LookupElementPresentation
import com.intellij.testFramework.fixtures.BasePlatformTestCase

class LeanCompletionTests : BasePlatformTestCase() {
    private val 源码 = "theorem «误差为正» : 1 = 1 := rfl\ntheorem «取整不变小» : 1 = 1 := rfl\nexample := "

    private fun 补全(输入: String, 前文: String = 源码, 后文: String = ""): Pair<List<String>, String> {
        myFixture.configureByText("A.lean", "$前文$输入<caret>$后文")
        val 项 = myFixture.completeBasic()
        val 名 = 项?.map { it.lookupString } ?: emptyList()
        if (项 != null && 项.isNotEmpty()) { myFixture.lookup.currentItem = 项.first { it.lookupString.contains("误差") || it.lookupString.contains("取整") || it.lookupString.contains("化简") }; myFixture.type('\n') }
        return 名 to myFixture.editor.document.text.removePrefix(前文)
    }

    fun `test 首字母补全并自动加引号`() {
        val (_, 结果) = 补全("wcwz")
        assertEquals("«误差为正»", 结果)
    }

    fun `test 全拼补全`() = assertEquals("«取整不变小»", 补全("quzheng").second)

    fun `test 已有左引号时不重复`() = assertEquals("«误差为正»", 补全("wc", 源码 + "«").let { "«" + it.second })

    fun `test 两边引号都有`() = assertEquals("«误差为正»", 补全("wc", 源码 + "«", "»").let { "«" + it.second })

    fun `test 不相关输入不出中文`() {
        myFixture.configureByText("A.lean", "${源码}zzz<caret>")
        val 名 = myFixture.completeBasic()?.map { it.lookupString } ?: emptyList()
        assertTrue(名.toString(), 名.none { it.contains("误差") || it.contains("取整") })
    }

    fun `test 递归收集导入文件里的名字和策略`() {
        myFixture.addFileToProject("lean-toolchain", "leanprover/lean4:v4.37.1")
        myFixture.addFileToProject("Calculus/Zh.lean", "import Mathlib.Tactic.Ring\nsyntax \"化简后用\" : zhWord\nmacro \"化简后用\" e:term : tactic => `(tactic| simpa using \$e)\n")
        myFixture.addFileToProject("Calculus/Dict.lean", "import Calculus.Zh\ntheorem «减零不变» : 1 = 1 := rfl\n")
        assertEquals("化简后用", 补全("hjhy", "import Calculus.Dict\nexample := by ").second)
        myFixture.configureByText("B.lean", "import Calculus.Dict\nexample := jlbb<caret>")
        val 项 = myFixture.completeBasic()
        val 名 = 项?.map { it.lookupString } ?: listOf(myFixture.editor.document.text)
        assertTrue(名.toString(), 名.any { it.contains("«减零不变»") })
    }

    fun `test 非Lean文件不受影响`() {
        myFixture.configureByText("A.txt", "«误差为正» wcwz<caret>")
        val 名 = myFixture.completeBasic()?.map { it.lookupString } ?: emptyList()
        assertTrue(名.toString(), 名.none { it.startsWith("«") })
    }

    fun `test 弹窗打开后逐字输入继续过滤`() {
        myFixture.configureByText("A.lean", "${源码}w<caret>")
        myFixture.completeBasic()
        // 只剩一个候选时 IDE 会直接上屏，所以再造一个同首字母的名字
        myFixture.configureByText("C.lean", "theorem «误差为负» : 1 = 1 := rfl\n${源码}w<caret>")
        myFixture.completeBasic()
        assertNotNull(myFixture.lookup)
        myFixture.type("uchaweizheng")
        assertEquals(listOf("«误差为正»"), myFixture.lookupElementStrings?.filter { it.startsWith("«") })
    }

    fun `test 拼音只显示一次`() {
        myFixture.configureByText("A.lean", "theorem «误差为负» : 1 = 1 := rfl\n${源码}wc<caret>")
        val 项 = myFixture.completeBasic().first { it.lookupString == "«误差为正»" }
        val 显示 = LookupElementPresentation.renderElement(项)
        val 全文 = 显示.itemText + (显示.tailText ?: "")
        assertEquals(全文, 1, 全文.count { it == '【' })
    }

    fun `test 注释里的名字不算`() {
        val 名 = 提取Lean中文名("/-- 见 «说明» -/\n-- «旧名»\ndef «新名» := 1\nnotation a \" 收敛到 \" A => c a A\ndef s := \"你好\"").map { it.文本 }
        assertEquals(listOf("新名", "收敛到"), 名)
    }
}
