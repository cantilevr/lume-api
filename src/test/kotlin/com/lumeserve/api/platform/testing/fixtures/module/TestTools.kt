package com.lumeserve.api.platform.testing.fixtures.module

import com.lumeserve.api.platform.security.AgentActor
import com.lumeserve.api.platform.security.CurrentCall
import com.lumeserve.api.shared.AccountId
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Import

@TestConfiguration(proxyBeanMethods = false)
@Import(AddWidgetTool::class, AddTestWineTool::class, BreakWidgetTool::class, WaitWidgetTool::class)
class TestTools

internal fun agentsAccount(): AccountId = (CurrentCall.get().actor as AgentActor).account
