package com.suvojeet.suvmusic.studio

import android.app.Application
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Simulated response envelopes. No account or paid cloud calls. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class DjResponseTest {
    private val content = """{"terms":"Road Trip","intro":"Ready to go?"}"""
    private val expected = DjPlan("road trip","Ready to go?")
    private fun choices(name: String, item: JSONObject) = JSONObject().put(name,JSONArray().put(item))

    @Test fun openAiJsonAndEmptyReply() {
        fun parse(value: String) = DjPlan.decode("OPENAI",choices("choices",
            JSONObject().put("message",JSONObject().put("content",value))))
        assertEquals(expected,parse(content))
        assertTrue(runCatching { parse("") }.isFailure)
        assertTrue(runCatching { parse("""{"terms":null}""") }.isFailure)
    }

    @Test fun geminiSplitContentIgnoresNonPublicParts() {
        val parts = JSONArray().put(JSONObject().put("thought",true).put("text","{}"))
            .put(JSONObject().put("text",content.take(10))).put(JSONObject().put("text",content.drop(10)))
        val reply = choices("candidates",JSONObject().put("content",JSONObject().put("parts",parts)))
        assertEquals(expected,DjPlan.decode("GEMINI",reply))
    }

    @Test fun anthropicTextAfterNonTextBlock() {
        val blocks = JSONArray().put(JSONObject().put("type","thinking"))
            .put(JSONObject().put("type","text").put("text","JSON\n$content\n"))
        assertEquals(expected,DjPlan.decode("ANTHROPIC",JSONObject().put("content",blocks)))
    }

    @Test fun aiMixAndBlendOpenDifferentEditors() {
        assertEquals(Source.FOR_YOU,MixEditor(StudioShortcut.MIX).source)
        assertEquals(Source.BLEND,MixEditor(StudioShortcut.BLEND).source)
        assertFalse(MixEditor(StudioShortcut.MIX).request(false).ai)
    }
}
