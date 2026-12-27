package dev.mutwakil.androidide.plugins.aicore.prompt.config

import dev.mutwakil.androidide.plugins.ai.prompt.PromptConfigStore



/** This plugin's prompt config, filled on activation and read by every chat turn. */
val sharedPromptConfig: PromptConfigStore<AgentPromptConfig> = PromptConfigStore(AgentPromptConfigParser)
