package com.devsstream.cafe.pos.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = Color(0xFF6F3B24),
                    onPrimary = Color.White,
                    primaryContainer = Color(0xFFFFDBC9),
                    onPrimaryContainer = Color(0xFF351306),
                    secondary = Color(0xFF42624B),
                    secondaryContainer = Color(0xFFC4E8CB),
                    surface = Color(0xFFFFFBFF),
                    surfaceVariant = Color(0xFFF3E9E3),
                    background = Color(0xFFFCF7F3)
                )
            ) { PosScreen() }
        }
    }
}
