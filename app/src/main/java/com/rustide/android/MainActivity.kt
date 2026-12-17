package com.rustide.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.rustide.android.ui.IdeScreen
import com.rustide.android.ui.IdeViewModel
import com.rustide.android.ui.theme.RustIdeTheme

class MainActivity : ComponentActivity() {
    private val viewModel: IdeViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            RustIdeTheme {
                IdeScreen(viewModel)
            }
        }
    }
}
