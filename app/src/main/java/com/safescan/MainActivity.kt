package com.safescan

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.Surface
import com.safescan.core.database.repository.ScanHistoryRepository
import com.safescan.ui.SafeScanApp
import com.safescan.ui.theme.SafeScanTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var historyRepository: ScanHistoryRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            SafeScanTheme {
                Surface {
                    SafeScanApp(historyRepository = historyRepository)
                }
            }
        }
    }
}
