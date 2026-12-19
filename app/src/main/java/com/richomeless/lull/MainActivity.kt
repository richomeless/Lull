package com.richomeless.lull

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.richomeless.lull.ui.LullApp
import com.richomeless.lull.ui.theme.LullTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LullTheme {
                LullApp()
            }
        }
    }
}
