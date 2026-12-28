/*
 * Copyright 2026 The OpenWeights Authors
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

package io.github.alpharomercoma.openweights.core.common.model

/**
 * What an ExecuTorch model is called once it is on the phone.
 *
 * Renaming on the way in, the way projectors already are, and for a sharper reason. Every
 * `.pte` repository on the Hub names its weights `model.pte`, so three installed models
 * would be three files called `model.pte` — and the family a `.pte` belongs to can only be
 * read off its name, since unlike a GGUF it carries no metadata the app can inspect.
 * `PromptTemplates` would have nothing to work with. The repository id is the only place
 * that information exists, so it becomes the file name.
 */
object ExecuTorchFileName {

    /** Punctuation a model name is allowed to keep. Everything else becomes a dash. */
    private const val KEPT_PUNCTUATION = "-_."

    /** A tokenizer saved beside the model it was exported with. */
    const val TOKENIZER_SUFFIX = ".tokenizer.json"

    /** The names a repository publishes its tokenizer under, best first. */
    val REMOTE_TOKENIZERS: List<String> = listOf("tokenizer.json", "tokenizer.model")

    /**
     * Whether [path] is one part of a model split across several files, such as a MediaTek
     * NPU export's `...-2k-chunk1of4.pte`.
     *
     * A part is never a model: it opens only beside its siblings and whatever runner joins
     * them, and on its own the runtime refuses it. Offered one file at a time, the parts of
     * the first recommended model were sixteen separate downloads on MT6991 phones, each of
     * which closed the app when opened (2026-10-09). Read from the name, whatever backend it
     * names, so a split export from a repository that does not say MediaTek is not offered
     * either.
     */
    fun isPartOfSplit(path: String): Boolean =
        SPLIT_PART.containsMatchIn(path.substringAfterLast('/'))

    private val SPLIT_PART =
        Regex("(chunk|part|shard)[-_]?\\d+[-_]?of[-_]?\\d+", RegexOption.IGNORE_CASE)

    /**
     * What to save the weights of [repoId] as: the repository's own name, plus `.pte`.
     *
     * `larryliu0820/Qwen3-1.7B-INT8-INT4-ExecuTorch-XNNPACK` becomes
     * `Qwen3-1.7B-INT8-INT4-ExecuTorch-XNNPACK.pte`, which still says "Qwen3" — and that
     * is the whole point, because that is how the prompt template is chosen.
     *
     * [weightsPath] joins in when the file inside the repository has a name of its own.
     * The official repositories publish exactly one `model.pte`, and for those the
     * repository name alone is the file name — which is also what every already-installed
     * model was saved as. But a repository like software-mansion's publishes three sizes
     * of one family (`1_7b/xnnpack/smollm2_1_7b_xnnpack_8da4w.pte`), and naming them all
     * after the repository would make the second download silently overwrite the first.
     */
    fun modelNameFor(repoId: String, weightsPath: String = ""): String =
        names(repoId, weightsPath).first

    /**
     * Every name [weightsPath] in [repoId] may be installed under, the current one first.
     *
     * The second, when there is one, is what a release before the path's backend was added
     * to a conflicting name called it (`…-Vulkan` repository, `xnnpack/` file). A copy saved
     * under it is still this file: it is reported as installed and resumed in place rather
     * than downloaded again beside itself, and keeps any setting stored under its name (codex QA).
     */
    fun installedNamesFor(repoId: String, weightsPath: String = ""): List<String> =
        names(repoId, weightsPath).toList().distinct()

    /** The current installed name and the one before the backend-conflict suffix. */
    private fun names(repoId: String, weightsPath: String): Pair<String, String> {
        val repo = repoId.substringAfterLast('/').sanitized()
        val file = weightsPath.substringAfterLast('/')
        val stem = if (file.endsWith(ModelFormat.PTE.suffix, ignoreCase = true)) {
            file.dropLast(ModelFormat.PTE.suffix.length)
        } else {
            file
        }
        // A generic `model.pte` says nothing, but its folder does: a repository holding
        // `1b/model.pte` and `3b/model.pte` would otherwise install both under one name
        // and the second download would silently replace the first (codex QA). The root
        // `model.pte` keeps the bare repository name, which is what every model already
        // installed was saved as.
        val directory = weightsPath.substringBeforeLast('/', "")
            .takeIf { it.isNotEmpty() }
            ?.sanitized()
        val distinct = stem.sanitized().takeIf { it.isNotEmpty() && !it.equals("model", true) }
            ?: directory
        val name = when (distinct) {
            null -> repo
            else -> "$repo-$distinct"
        }
        // The delegate is read off the installed name, so a GPU build whose folder alone says
        // `vulkan/` keeps that in its name: otherwise it would install over the CPU build of
        // the same file name and then be taken for one (codex QA).
        // Decided by the file and its folder alone: the repository's own name can carry a
        // backend marker and must not suppress this (codex QA).
        val gpuOnlyByFolder = CompiledBackend.of(directory.orEmpty()) == CompiledBackend.VULKAN &&
            CompiledBackend.of(distinct.orEmpty()) != CompiledBackend.VULKAN
        val named = if (gpuOnlyByFolder) "$name-vulkan" else name
        // A repository named for one backend can hold another's folder (`…-Vulkan` holding
        // `xnnpack/…`). When the name would read as the repository's backend, the path's is
        // added last, which is the one CompiledBackend.of believes (codex QA). Names that read
        // as nothing are left alone, which is what every installed file is already called.
        val pathBackend = CompiledBackend.of(weightsPath)
        val nameBackend = CompiledBackend.of(named)
        val fixed = when {
            pathBackend == CompiledBackend.UNKNOWN -> named
            nameBackend == CompiledBackend.UNKNOWN || nameBackend == pathBackend -> named
            else -> "$named-${pathBackend.name.lowercase()}"
        }
        return fixed + ModelFormat.PTE.suffix to named + ModelFormat.PTE.suffix
    }

    /**
     * [installedName], without its extension, as a screen should show it.
     *
     * Our exports name the model in the repository and again in the file, so the installed name
     * says it twice: `LFM2.5-2.6B-q8kv-ExecuTorch-LFM2.5-2.6B-q8kv-8da4w-gptq-4k`. The second
     * half is the whole of it. For display only: the installed name is the key settings and
     * conversations are stored under.
     */
    fun displayNameFor(installedName: String): String =
        SAID_TWICE.matchEntire(installedName)?.groupValues?.get(2) ?: installedName

    private val SAID_TWICE = Regex("(.+)-ExecuTorch-(\\1-.+)")

    /** Where the tokenizer for [modelFileName] lives: beside it, under the same stem. */
    fun tokenizerNameFor(modelFileName: String): String =
        modelFileName.substringBeforeLast('.') + TOKENIZER_SUFFIX

    /** True for a file in a repository that is the tokenizer we need. */
    fun isRemoteTokenizer(path: String): Boolean = path.substringAfterLast('/') in REMOTE_TOKENIZERS

    /**
     * A repository name reduced to something safe to use as a file name.
     *
     * A repository is somebody else's data and its name reaches a path here, so anything
     * that is not plainly part of a name becomes a dash — which covers the separators of
     * this system and of others.
     *
     * A dot is kept, and that is not an oversight. Model names are full of them: `1.7B`,
     * `Qwen2.5`, `LFM2.5`. Dropping them rewrote `Qwen3-1.7B` as `Qwen3-1-7B`, which is a
     * different model as far as anybody reading the list is concerned. What makes keeping
     * them safe is trimming them from the ends, so a repository called `..` reduces to
     * nothing and falls back to a name rather than reaching a parent directory.
     */
    private fun String.sanitized(): String =
        map { if (it.isLetterOrDigit() || it in KEPT_PUNCTUATION) it else '-' }
            .joinToString("")
            .trim('-', '.')
            .ifEmpty { "model" }
}
