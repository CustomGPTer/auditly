// SPDX-License-Identifier: GPL-3.0-only
// Auditly – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.auditly

import androidx.activity.ComponentActivity
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uk.jj.auditly.data.PermUse
import uk.jj.auditly.ui.screens.PermRow

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class ExpandTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    @Test fun plain() {
        val d = FakeData.result.permDef("android.permission.READ_CONTACTS")
        rule.setContent { PermRow(d, PermUse(d.name, true), Modifier, {}) }
        rule.onNodeWithText("Read your contacts").performClick()
        rule.onNodeWithText("How it can be misused", substring = true).assertExists()
    }
    @Config(qualifiers = "w400dp-h2400dp")
    @Test fun fullScreen() {
        rule.setContent {
            androidx.compose.runtime.CompositionLocalProvider(uk.jj.auditly.ui.components.LocalIcons provides uk.jj.auditly.data.LetterIcons()) {
                uk.jj.auditly.ui.screens.AppDetailScreen(FakeData.result, "com.supertorch.flashlight", FakeData.details, {}, {})
            }
        }
        rule.onNodeWithText("Read your contacts").performClick()
        rule.onNodeWithText("How it can be misused", substring = true).assertExists()
    }
    @Test fun inLazy() {
        val d = FakeData.result.permDef("android.permission.READ_CONTACTS")
        rule.setContent { LazyColumn { item { PermRow(d, PermUse(d.name, true), Modifier, {}) } } }
        rule.onNodeWithText("Read your contacts").performClick()
        rule.onNodeWithText("How it can be misused", substring = true).assertExists()
    }
}
