package com.gowthamg.pulse

import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.javascriptengine.JavaScriptSandbox
import androidx.lifecycle.lifecycleScope
import com.gowthamg.pulse.ui.theme.PulseTheme
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import org.json.JSONObject

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PulseTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    var code by remember { mutableStateOf("console.log('Hello, World!')") }
                    var output by remember { mutableStateOf("") }

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Top
                    ) {
                        Spacer(modifier = Modifier.height(24.dp))
                        OutlinedTextField(
                            value = code,
                            onValueChange = { code = it },
                            label = { Text("JavaScript") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(200.dp),
                            minLines = 6
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = {
                                lifecycleScope.launch {
                                    output = runJs(code)
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Run Hello")
                        }
                        Spacer(modifier = Modifier.height(24.dp))
                        if (output.isNotEmpty()) {
                            Text(
                                text = "Output:",
                                style = MaterialTheme.typography.labelLarge
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = output,
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                    }
                }
            }
        }
    }

    private suspend fun runJs(userCode: String): String {
        val wrapped = """
            var __out = [];
            var __commands = [];
            var console = {
                log:   function() { __out.push(Array.prototype.slice.call(arguments).map(String).join(' ')); },
                error: function() { __out.push('Error: ' + Array.prototype.slice.call(arguments).map(String).join(' ')); },
                warn:  function() { __out.push('Warn: '  + Array.prototype.slice.call(arguments).map(String).join(' ')); }
            };
            function toast(msg) { __commands.push(JSON.stringify({type:'toast', msg: String(msg)})); }
            function vibrate(ms) { __commands.push(JSON.stringify({type:'vibrate', ms: ms || 300})); }
            function sleep(ms) { var s = Date.now(); while (Date.now() - s < ms) {} }
            $userCode
            JSON.stringify({ output: __out.join('\n') || '(no output)', commands: __commands })
        """.trimIndent()

        return try {
            val sandbox = JavaScriptSandbox.createConnectedInstanceAsync(this).await()
            val json = sandbox.use {
                val isolate = it.createIsolate()
                isolate.use {
                    isolate.evaluateJavaScriptAsync(wrapped).await() ?: "{}"
                }
            }
            val result = JSONObject(json)
            val commands = result.getJSONArray("commands")
            for (i in 0 until commands.length()) {
                val cmd = JSONObject(commands.getString(i))
                when (cmd.getString("type")) {
                    "toast" -> withContext(Dispatchers.Main) {
                        Toast.makeText(this@MainActivity, cmd.getString("msg"), Toast.LENGTH_SHORT).show()
                    }
                    "vibrate" -> withContext(Dispatchers.Main) {
                        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            (getSystemService(VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
                        } else {
                            @Suppress("DEPRECATION")
                            getSystemService(VIBRATOR_SERVICE) as Vibrator
                        }
                        vibrator.vibrate(VibrationEffect.createOneShot(cmd.getLong("ms"), VibrationEffect.DEFAULT_AMPLITUDE))
                    }
                }
            }
            result.getString("output")
        } catch (e: Exception) {
            "Error: ${e.message}"
        }
    }
}
