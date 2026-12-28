/*
 * Copyright 2026 Alpha Romer Coma
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package io.github.alpharomercoma.openweights.core.hub

import com.google.common.truth.Truth.assertThat
import kotlinx.serialization.json.Json
import org.junit.Test

/** The shortlist, its files, and what a row fetched by id says about itself. */
class RecommendedFilesTest {
    @Test
    fun `every recommended repository names one of its own files to start with`() {
        assertThat(RECOMMENDED_FILES.keys).containsExactlyElementsIn(RECOMMENDED)
        RECOMMENDED_FILES.forEach { (repository, file) ->
            val model = repository.substringAfter('/').removeSuffix("-ExecuTorch")
            assertThat(file).startsWith("xnnpack/$model-")
            assertThat(file).endsWith("-4k.pte")
        }
    }

    @Test
    fun `the whole shortlist keeps its KV cache in 8 bits`() {
        (RECOMMENDED + EXPERIMENTAL).forEach { assertThat(it).endsWith("-q8kv-ExecuTorch") }
    }

    @Test
    fun `a repository fetched by id says its runtime and its cache width`() {
        // The shortlist is fetched by id, and until 2026-12-29 every row on it read as a GGUF.
        val eightBit = fetched("executorch", "int8-kv-cache")
        assertThat(eightBit.isCompiled).isTrue()
        assertThat(eightBit.hasEightBitCache).isTrue()

        assertThat(fetched("executorch").hasEightBitCache).isFalse()
        assertThat(fetched("gguf", "int8-kv-cache").isCompiled).isFalse()
        assertThat(fetched("gguf", "int8-kv-cache").hasEightBitCache).isFalse()
    }

    private fun fetched(vararg tags: String): HubModel {
        val list = tags.joinToString(",") { "\"$it\"" }
        return Json.decodeFromString<DetailEntry>("""{"id":"a/b","tags":[$list]}""").toModel()
    }
}
