package com.sonopulse.echoguide

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.sonopulse.echoguide.core.data.AppLanguage
import com.sonopulse.echoguide.core.data.AppSettings
import com.sonopulse.echoguide.core.data.ChecklistKeys
import com.sonopulse.echoguide.core.data.EchoRepository
import com.sonopulse.echoguide.core.data.ProtocolState
import com.sonopulse.echoguide.core.data.SettingsRepository
import com.sonopulse.echoguide.core.data.ThemeMode
import com.sonopulse.echoguide.core.data.settingsMigrations
import com.sonopulse.echoguide.core.media.LocalVideoSurfaceEnabled
import com.sonopulse.echoguide.core.media.MediaRegistry
import com.sonopulse.echoguide.core.ui.DarkEchoColors
import com.sonopulse.echoguide.core.ui.EchoColors
import com.sonopulse.echoguide.core.ui.EchoScopeLogo
import com.sonopulse.echoguide.core.ui.EchoScopeTheme
import com.sonopulse.echoguide.core.ui.LightEchoColors
import com.sonopulse.echoguide.features.calculators.ClinicalCalculatorsScreen
import com.sonopulse.echoguide.features.calculators.EchoCalculator
import com.sonopulse.echoguide.features.cockpit.StepNavigator
import com.sonopulse.echoguide.features.cockpit.ViewCockpit
import com.sonopulse.echoguide.features.pathology.PathologyGallery
import com.sonopulse.echoguide.features.settings.DatabaseStatus
import com.sonopulse.echoguide.features.settings.SettingsScreen
import com.sonopulse.echoguide.features.settings.SettingsUiState
import com.sonopulse.echoguide.features.settings.protocolImageAssets
import com.sonopulse.echoguide.features.settings.protocolLoopAssets
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Settings screen in light / dark and Arabic (RTL), and the cockpit in light mode (screenshots checked by eye). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h1400dp-xxhdpi")
class SettingsAndThemeTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val active = SettingsUiState(
        AppSettings(themeMode = ThemeMode.LIGHT),
        DatabaseStatus.Active(views = 10, steps = 52, loops = 34, pathologyCases = 14, valves = 4, schemaVersion = 3, verifiedAt = 1_794_000_000_000)
    )

    private fun settings(colors: EchoColors, language: AppLanguage, name: String) {
        var direction: LayoutDirection? = null
        compose.setContent {
            EchoScopeTheme(colors = colors, language = language) {
                LocalizedRoot(language) {
                    direction = LocalLayoutDirection.current
                    Column(Modifier.fillMaxSize()) {
                        SettingsScreen(active.copy(settings = active.settings.copy(language = language)), language, {}, {}, {})
                    }
                }
            }
        }
        compose.waitForIdle()
        assertEquals(if (language.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr, direction)
        System.setProperty("roborazzi.test.record", "true")
        compose.onRoot().captureRoboImage("build/cockpit-screens/settings_$name.png")
    }

    @Test
    fun settingsLightGerman() {
        settings(LightEchoColors, AppLanguage.DE, "light_de")
        // quick controls on top, every card collapsed
        compose.onNodeWithText("Deutsch").assertIsDisplayed()
        compose.onNodeWithText("Hell").assertIsDisplayed()
        compose.onNodeWithText("Über EchoScope & Bildnachweise").assertIsDisplayed()
        compose.onNodeWithText("Offline-Datenbank aktiv", substring = true).assertIsDisplayed()
        compose.onNodeWithText("13\u2069 Leitlinien", substring = true).assertIsDisplayed()
        compose.onNodeWithText("EchoScope ist ausschließlich", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Systeminformationen anzeigen").assertDoesNotExist()
        // a card opens on tap
        compose.onNodeWithText("Medizinischer Haftungsausschluss").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("EchoScope ist ausschließlich", substring = true).assertExists()
        compose.onNodeWithText("Kontakt, Feedback & Systeminformationen").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Systeminformationen anzeigen").assertExists()
        compose.onNodeWithText("Android ", substring = true).assertDoesNotExist()   // device data only on request
        compose.onRoot().captureRoboImage("build/cockpit-screens/settings_light_de_open.png")
    }

    @Test
    fun brandLogoVector() {
        compose.setContent {
            androidx.compose.foundation.layout.Row {
                EchoScopeLogo(size = 320.dp)
                EchoScopeLogo(size = 38.dp)
            }
        }
        compose.waitForIdle()
        System.setProperty("roborazzi.test.record", "true")
        compose.onRoot().captureRoboImage("build/cockpit-screens/logo_vector.png")
    }


    @Test
    fun settingsDarkArabicIsRtl() {
        settings(DarkEchoColors, AppLanguage.AR, "dark_ar")
        compose.onNodeWithText("إخلاء مسؤولية طبي").assertExists()
        compose.onNodeWithText("العربية").assertExists()
    }

    @Test
    fun settingsDarkEnglish() = settings(DarkEchoColors, AppLanguage.EN, "dark_en")

    @Test
    @Config(qualifiers = "w360dp-h780dp-xxhdpi")
    fun cockpitInLightModeKeepsImagingLeftToRight() {
        val protocol = runBlocking {
            (EchoRepository.load(ApplicationProvider.getApplicationContext()) as ProtocolState.Ready).protocol
        }
        val view = protocol.allViews.first { it.id == "apical_5c" }.copy(videoAsset = "loops/robolectric_placeholder.mp4")
        compose.mainClock.autoAdvance = false
        compose.setContent {
            CompositionLocalProvider(LocalVideoSurfaceEnabled provides false) {
                EchoScopeTheme(colors = LightEchoColors, language = AppLanguage.AR) {
                    LocalizedRoot(AppLanguage.AR) {
                        ViewCockpit(
                            protocol = protocol, view = view, language = AppLanguage.AR,
                            navigator = StepNavigator(view.steps[2], "3 / ${view.steps.size}", true, false, {}, {}),
                            onSelectView = {}
                        )
                    }
                }
            }
        }
        repeat(8) {
            Thread.sleep(150)
            compose.mainClock.advanceTimeBy(300)
        }
        compose.onNodeWithText("خماسي الحجرات").assertExists()
        System.setProperty("roborazzi.test.record", "true")
        compose.onRoot().captureRoboImage("build/cockpit-screens/cockpit_light_ar_a5c.png")
    }

    @Test
    @Config(qualifiers = "w400dp-h1000dp-xxhdpi")
    fun pathologyGalleryForAorticValve() {
        val protocol = runBlocking {
            (EchoRepository.load(ApplicationProvider.getApplicationContext()) as ProtocolState.Ready).protocol
        }
        val cases = protocol.pathologyForValve("aortic")
        compose.mainClock.autoAdvance = false
        compose.setContent {
            CompositionLocalProvider(LocalVideoSurfaceEnabled provides false) {
                EchoScopeTheme(colors = DarkEchoColors, language = AppLanguage.DE) {
                    LocalizedRoot(AppLanguage.DE) {
                        Column(Modifier.fillMaxSize().padding(12.dp)) {
                            PathologyGallery(protocol, cases.sortedBy { it.id != "as_severe" }, AppLanguage.DE, Modifier.weight(1f))
                        }
                    }
                }
            }
        }
        repeat(10) {
            Thread.sleep(150)
            compose.mainClock.advanceTimeBy(300)
        }
        assertEquals(2, compose.onAllNodesWithText("Hochgradige Aortenklappenstenose").fetchSemanticsNodes().size)  // chip + title
        System.setProperty("roborazzi.test.record", "true")
        compose.onRoot().captureRoboImage("build/cockpit-screens/pathology_aortic_de.png")
    }

    @Test
    fun legacyPreferencesMigrateIntoDataStore() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        // 1.x state in "echoscope_prefs": the language and the caliper switch (both carried over).
        context.getSharedPreferences("echoscope_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putString("app_language", "de").putBoolean("caliper_overlay", false).commit()
        // A fresh store with the app's migrations (the process-wide store may already be initialised).
        val file = java.io.File(context.filesDir, "migration_test.preferences_pb").apply { delete() }
        val store = androidx.datastore.preferences.core.PreferenceDataStoreFactory.create(
            migrations = com.sonopulse.echoguide.core.data.settingsMigrations(context),
            scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO + kotlinx.coroutines.SupervisorJob()),
            produceFile = { file }
        )
        val migrated = runBlocking { store.data.first() }
        assertEquals("de", migrated[androidx.datastore.preferences.core.stringPreferencesKey("app_language")])
        assertEquals(false, migrated[androidx.datastore.preferences.core.booleanPreferencesKey("caliper_overlay")])
    }

    @Test
    fun caliperChoiceAndChecklistsPersist() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        runBlocking {
            val repository = SettingsRepository(context)
            repository.setCaliperOverlay(false)
            assertFalse(SettingsRepository(context).settings.first().caliperOverlay)   // new instance, same store
            repository.setCaliperOverlay(true)
            assertTrue(repository.settings.first().caliperOverlay)

            repository.clearChecklist("")
            val plax = ChecklistKeys.view("plax_standard")
            val aortic = ChecklistKeys.valve("aortic")
            repository.setChecked("${plax}0", true)
            repository.setChecked("${plax}3", true)
            repository.setChecked("${aortic}1#2", true)
            repository.setChecked("${plax}3", false)
            assertEquals(setOf("${plax}0", "${aortic}1#2"), SettingsRepository(context).checklist.first())
            // Reset clears one view only
            repository.clearChecklist(plax)
            assertEquals(setOf("${aortic}1#2"), repository.checklist.first())
            repository.clearChecklist("")
        }
    }

    @Test
    fun databaseCheckCoversEveryReferencedAsset() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val protocol = runBlocking { (EchoRepository.load(context) as ProtocolState.Ready).protocol }
        val loops = protocolLoopAssets(protocol)
        val images = protocolImageAssets(protocol)
        // Coverage: orientation in all languages, light schema rasters, ES frames, valve traces and examples.
        assertTrue(images.any { it.endsWith("_ar.svg") } && images.any { it.endsWith("_de.svg") })
        assertTrue(images.any { it.endsWith("_light.webp") } && images.any { "_es_" in it })
        assertTrue(images.containsAll(protocol.valves.flatMap { v -> v.measurements.mapNotNull { it.trace?.asset } }))
        val missing = (loops + images).map { MediaRegistry.resolve(it) }.filterNot { EchoRepository.assetExists(context, it) }
        assertEquals(emptyList<String>(), missing)
    }

    @Test
    @Config(qualifiers = "w360dp-h900dp-xxhdpi")
    fun diastologyCalculatorArabic() {
        compose.setContent {
            EchoScopeTheme(colors = DarkEchoColors, language = AppLanguage.AR) {
                LocalizedRoot(AppLanguage.AR) {
                    ClinicalCalculatorsScreen(AppLanguage.AR, Modifier.fillMaxSize(), initial = EchoCalculator.DIASTOLE)
                }
            }
        }
        compose.waitForIdle()
        // Second-step section and resource strings in Arabic
        compose.onNodeWithText("إذا تعارضت القيم أعلاه أو غاب TR:").assertExists()
        compose.onNodeWithText("الوظيفة الانبساطية (ASE 2025)").assertExists()
        System.setProperty("roborazzi.test.record", "true")
        compose.onRoot().captureRoboImage("build/cockpit-screens/calc_diastole_ar.png")
    }

    @Test
    @Config(qualifiers = "w360dp-h900dp-xxhdpi")
    fun lvMassCalculatorArabicShowsTheGeometry() {
        compose.setContent {
            EchoScopeTheme(colors = DarkEchoColors, language = AppLanguage.AR) {
                LocalizedRoot(AppLanguage.AR) {
                    ClinicalCalculatorsScreen(AppLanguage.AR, Modifier.fillMaxSize(), initial = EchoCalculator.LV_MASS)
                }
            }
        }
        compose.waitForIdle()
        val fields = compose.onAllNodes(hasSetTextAction())
        listOf("١٫٥", "5,0", "1.4", "80", "175").forEachIndexed { i, v -> fields[i].performTextInput(v) }
        compose.waitForIdle()
        // 1.5 / 5.0 / 1.4 cm, 80 kg / 175 cm → LVMI ≈ 158 g/m², RWT 0.56
        compose.onNodeWithText("ضخامة متحدة المركز", substring = true).assertExists()
        System.setProperty("roborazzi.test.record", "true")
        compose.onRoot().captureRoboImage("build/cockpit-screens/calc_lvmass_ar.png")
    }
}
