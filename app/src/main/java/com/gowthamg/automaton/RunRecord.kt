package com.gowthamg.automaton

import java.util.UUID

data class RunRecord(
    val id: String = UUID.randomUUID().toString(),
    val automationId: String,
    val automationName: String,  // denormalized — survives automation deletion
    val triggeredAt: Long,       // System.currentTimeMillis()
    val success: Boolean,
    val output: String           // joined output lines; error lines prefixed "Error: "
)
