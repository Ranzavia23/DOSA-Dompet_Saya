package id.dosa.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import id.dosa.app.ui.navigation.DosaApp
import id.dosa.app.ui.theme.DosaTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val repository = (application as DosaApplication).container.ledgerRepository
        setContent {
            DosaTheme {
                DosaApp(repository = repository)
            }
        }
    }
}
