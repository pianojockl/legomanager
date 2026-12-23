package com.legomanager.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.legomanager.app.ui.theme.LegoManagerTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val repository = (application as LegoManagerApplication).repository
        setContent {
            LegoManagerTheme {
                LegoManagerApp(repository)
            }
        }
    }
}
