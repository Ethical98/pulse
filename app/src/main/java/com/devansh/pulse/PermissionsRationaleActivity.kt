package com.devansh.pulse

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.devansh.pulse.ui.theme.PulseColors
import com.devansh.pulse.ui.theme.PulseTheme

/** Privacy policy shown by Health Connect when the user asks why Pulse wants access. */
class PermissionsRationaleActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            PulseTheme {
                Column(
                    Modifier.fillMaxSize().background(PulseColors.Bg).verticalScroll(rememberScrollState()).padding(24.dp)
                ) {
                    Text("Pulse privacy policy", style = MaterialTheme.typography.headlineSmall)
                    Spacer(Modifier.height(16.dp))
                    Text(
                        "Pulse reads activity, heart rate, heart-rate variability, sleep, calories, body measurements, " +
                            "respiration, blood oxygen, skin temperature, VO₂ max, hydration and nutrition from Health Connect " +
                            "to calculate active calories, strain, recovery, sleep performance, stress and health age.\n\n" +
                            "All data is processed on this device. Pulse has no servers, no accounts, no analytics and no internet " +
                            "permission, so your health data never leaves your phone. Pulse never writes to Health Connect.\n\n" +
                            "You can revoke access at any time in Settings → Health Connect → App permissions → Pulse. " +
                            "Uninstalling Pulse deletes everything it has stored.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
}
