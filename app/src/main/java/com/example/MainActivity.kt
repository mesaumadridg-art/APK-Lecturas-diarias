package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.example.data.ReadingRepository
import com.example.data.room.AppDatabase
import com.example.ui.AppViewModelFactory
import com.example.ui.MainScreen
import com.example.ui.theme.MyApplicationTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        
        val database = AppDatabase.getDatabase(this)
        val repository = ReadingRepository(database.readingDao())
        val factory = AppViewModelFactory(repository)
        
        setContent {
            val isDarkTheme = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
            MyApplicationTheme(darkTheme = isDarkTheme.value) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = androidx.compose.material3.MaterialTheme.colorScheme.background
                ) {
                    MainScreen(viewModelFactory = factory, isDarkTheme = isDarkTheme.value, onToggleTheme = { isDarkTheme.value = !isDarkTheme.value })
                }
            }
        }
    }
}
