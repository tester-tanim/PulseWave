package io.github.testertanim.pulsewave

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.NavHostController
import io.github.testertanim.pulsewave.ui.Routes
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Artist and genre names come from file tags and travel inside the route. */
class RoutesTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun anyNameArrivesAsItWas() {
        lateinit var navigation: NavHostController
        val received = mutableListOf<String?>()
        compose.setContent {
            navigation = rememberNavController()
            NavHost(navigation, startDestination = "start") {
                composable("start") {}
                composable(Routes.ARTIST) { received += it.arguments?.getString("artist") }
            }
        }
        val names = listOf("ac/dc", "what? #1", "100% pure", "a%20b", "অরণ্য & co+")

        names.forEach { name ->
            compose.runOnIdle { navigation.navigate(Routes.artist(name)) }
            compose.waitForIdle()
        }

        assertEquals(names, received.distinct())
    }
}
