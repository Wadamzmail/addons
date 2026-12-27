package dev.mutwakil.androidide.plugins.aiagentclaude.prompt.config

import dev.mutwakil.androidide.plugins.ai.prompt.PromptConfigStore



/** This plugin's prompt config, filled on activation and read by every chat turn. */
val sharedPromptConfig: PromptConfigStore<ClaudePromptConfig> = PromptConfigStore(ClaudePromptConfigParser)
