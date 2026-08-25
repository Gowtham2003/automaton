package com.gowthamg.pulse.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExploreScreen() {
    Scaffold(topBar = { TopAppBar(title = { Text("Explore") }) }) { innerPadding ->
        EmptyMessage(
            title = "No plugins yet",
            message = "Ready-made automations you can install will appear here",
            modifier = Modifier.padding(innerPadding)
        )
    }
}
