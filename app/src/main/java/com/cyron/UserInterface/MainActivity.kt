package com.cyron.UserInterface

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity
import com.cyron.CyronApplication
import com.cyron.LoggingEngine.LogCategory
import com.cyron.UserInterface.theme.CyronTheme

class MainActivity : FragmentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val container = (application as CyronApplication).container
        container.loggingEngine.log(LogCategory.SYSTEM, "CYRON UI opened.")

        setContent {
            CyronTheme {
                CyronApp(container = container, activity = this@MainActivity)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        (application as? CyronApplication)?.container?.securityEngine?.refreshBiometricAvailability()
    }
}
