package com.notepad.app.desktop

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertTrue

class CommonMarkMarkdownServiceTest {
    private val service = CommonMarkMarkdownService()

    @Test
    fun rendersMarkdownAsHtml() = runTest {
        val preview = service.render(
            """
            # title
            ## subtitle
            
            **bold**
            
            - one
            - two
            
            > quote
            
            ```kotlin
            val name = "korea"
            ```
            """.trimIndent()
        )

        assertContains(preview.html, "<h1>title</h1>")
        assertContains(preview.html, "<h2>subtitle</h2>")
        assertContains(preview.html, "<strong>bold</strong>")
        assertContains(preview.html, "<ul>")
        assertContains(preview.html, "<blockquote>")
        assertContains(preview.html, "<pre><code")
    }

    @Test
    fun normalizesHeadingWithoutSpaceBeforeParsing() = runTest {
        val preview = service.render(
            """
            ##korea
            #kdl
            """.trimIndent()
        )

        assertContains(preview.html, "<h2>korea</h2>")
        assertContains(preview.html, "<h1>kdl</h1>")
    }

    @Test
    fun blankMarkdownProducesEmptyPreview() = runTest {
        val preview = service.render("   ")

        assertTrue(preview.isEmpty)
    }
}
