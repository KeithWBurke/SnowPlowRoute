package ca.keithburke.snowplowroute

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity
import ca.keithburke.snowplowroute.ui.SnowPlowApp
import ca.keithburke.snowplowroute.ui.theme.SnowPlowTheme

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val app = application as SnowPlowRouteApp
        setContent {
            SnowPlowTheme {
                SnowPlowApp(app, this)
            }
        }
    }
}
