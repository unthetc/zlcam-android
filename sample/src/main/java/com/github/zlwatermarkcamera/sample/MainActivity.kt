package com.github.zlwatermarkcamera.sample

import android.Manifest
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.github.zlwatermarkcamera.api.WatermarkCameraCallbacks
import com.github.zlwatermarkcamera.ui.ZlWatermarkCameraScreen

/** Sample host screen. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val locationPort = GeocoderLocationLinePort(applicationContext)
        setContent {
            var locationGrantTick by remember { mutableIntStateOf(0) }
            val locationPermissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestMultiplePermissions(),
            ) { result ->
                val ok = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                    result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
                if (ok) locationGrantTick++
            }
            LaunchedEffect(Unit) {
                locationPermissionLauncher.launch(
                    arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION,
                    ),
                )
            }
            MaterialTheme {
                Surface(Modifier.fillMaxSize(), color = Color.Black) {
                    ZlWatermarkCameraScreen(
                        ownerKey = "sample",
                        locationPort = locationPort,
                        showPublishAction = true,
                        locationGrantTick = locationGrantTick,
                        requestLocationPermission = {
                            locationPermissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION,
                                ),
                            )
                        },
                        callbacks = WatermarkCameraCallbacks(
                            onSendChat = { path ->
                                Toast.makeText(this, "Send: $path", Toast.LENGTH_SHORT).show()
                            },
                            onPublish = { path ->
                                Toast.makeText(this, "Publish: $path", Toast.LENGTH_SHORT).show()
                            },
                        ),
                        onBack = { finish() },
                    )
                }
            }
        }
    }
}
