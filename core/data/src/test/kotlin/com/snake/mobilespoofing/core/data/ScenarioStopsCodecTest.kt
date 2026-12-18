package com.snake.mobilespoofing.core.data

import org.junit.Assert.assertEquals
import org.junit.Test

class ScenarioStopsCodecTest {

    @Test
    fun `encode emits a json array with stable double formatting`() {
        assertEquals("[0.0,5.0]", ScenarioStopsCodec.encode(listOf(0.0, 5.0)))
        assertEquals("[1.5,0.25,3.0]", ScenarioStopsCodec.encode(listOf(1.5, 0.25, 3.0)))
    }

    @Test
    fun `encode of an empty list is an empty json array`() {
        assertEquals("[]", ScenarioStopsCodec.encode(emptyList()))
    }

    @Test
    fun `encode then decode round-trips stops`() {
        val original = listOf(0.0, 5.0, 0.0, 12.5)
        val encoded = ScenarioStopsCodec.encode(original)

        assertEquals(original, ScenarioStopsCodec.decode(encoded))
    }

    @Test
    fun `decode accepts integer and decimal numbers`() {
        assertEquals(listOf(0.0, 5.0, 0.0), ScenarioStopsCodec.decode("[0,5,0]"))
        assertEquals(listOf(1.5, 2.25), ScenarioStopsCodec.decode("[1.5, 2.25]"))
        assertEquals(emptyList<Double>(), ScenarioStopsCodec.decode("[]"))
        assertEquals(listOf(0.0, 5.0), ScenarioStopsCodec.decode(" [ 0 , 5 ] "))
    }

    @Test
    fun `null and blank decode to an empty list`() {
        assertEquals(emptyList<Double>(), ScenarioStopsCodec.decode(null))
        assertEquals(emptyList<Double>(), ScenarioStopsCodec.decode(""))
        assertEquals(emptyList<Double>(), ScenarioStopsCodec.decode("   "))
    }

    @Test
    fun `malformed json decodes to an empty list instead of throwing`() {
        listOf(
            "null",
            "not json",
            "[",
            "{}",
            "{\"a\":1}",
            "[0,5",
            "5",
            "[0,\"5\"]",
            "[0,null]",
            "[0,true]",
            "[[0]]",
            "[0,{}]",
        ).forEach { bad ->
            assertEquals("expected empty list for $bad", emptyList<Double>(), ScenarioStopsCodec.decode(bad))
        }
    }

    @Test
    fun `negative stops decode to zero`() {
        assertEquals(listOf(0.0, 5.0, 0.0), ScenarioStopsCodec.decode("[-3,5,-0.5]"))
        assertEquals(listOf(0.0, 0.0), ScenarioStopsCodec.decode("[-0.0001,-100]"))
    }

    @Test
    fun `negative and non-finite stops encode as zero`() {
        assertEquals(
            "[0.0,5.0,0.0,0.0,0.0]",
            ScenarioStopsCodec.encode(
                listOf(-3.0, 5.0, Double.NaN, Double.POSITIVE_INFINITY, -0.0),
            ),
        )
        assertEquals(
            listOf(0.0, 5.0, 0.0, 0.0, 0.0),
            ScenarioStopsCodec.decode(
                ScenarioStopsCodec.encode(
                    listOf(-3.0, 5.0, Double.NaN, Double.POSITIVE_INFINITY, -0.0),
                ),
            ),
        )
    }
}
