package com.sensorlab.watch

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.navigation.NavType
import androidx.navigation.navArgument
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import com.sensorlab.watch.ui.screens.BaroScreen
import com.sensorlab.watch.ui.screens.CompassScreen
import com.sensorlab.watch.ui.screens.GpsScreen
import com.sensorlab.watch.ui.screens.HeartScreen
import com.sensorlab.watch.ui.screens.HomeScreen
import com.sensorlab.watch.ui.screens.InventoryScreen
import com.sensorlab.watch.ui.screens.LightScreen
import com.sensorlab.watch.ui.screens.MagnetScreen
import com.sensorlab.watch.ui.screens.MotionScreen
import com.sensorlab.watch.ui.screens.SensorDetailScreen
import com.sensorlab.watch.ui.screens.TempScreen
import com.sensorlab.watch.ui.theme.SensorLabTheme

class MainActivity : ComponentActivity() {
    override fun onResume() {
        super.onResume()
        // Keep Wear OS in the interactive display state while Sensor Lab is in use.
        // This is scoped to the visible Activity; no background wake lock is held.
        window.decorView.setKeepScreenOn(true)
    }

    override fun onPause() {
        window.decorView.setKeepScreenOn(false)
        super.onPause()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            SensorLabTheme {
                SensorLabApp()
            }
        }
    }
}

@Composable
fun SensorLabApp() {
    // Swipe-to-dismiss = the standard Wear OS / One UI Watch back gesture.
    val navController = rememberSwipeDismissableNavController()
    SwipeDismissableNavHost(
        navController = navController,
        startDestination = "home",
    ) {
        composable("home") {
            HomeScreen(onOpen = { route -> navController.navigate(route) })
        }
        composable("compass") { CompassScreen() }
        composable("magnet") { MagnetScreen() }
        composable("baro") { BaroScreen() }
        composable("temp") { TempScreen() }
        composable("motion") { MotionScreen() }
        composable("heart") { HeartScreen() }
        composable("light") { LightScreen() }
        composable("gps") { GpsScreen() }
        composable("inventory") {
            InventoryScreen(onOpen = { type, sensorId ->
                navController.navigate("sensor/$type/$sensorId")
            })
        }
        composable(
            "sensor/{type}/{sensorId}",
            arguments = listOf(
                navArgument("type") { type = NavType.IntType },
                navArgument("sensorId") { type = NavType.IntType },
            ),
        ) { entry ->
            SensorDetailScreen(
                sensorType = entry.arguments?.getInt("type") ?: 0,
                sensorId = entry.arguments?.getInt("sensorId"),
            )
        }
    }
}
