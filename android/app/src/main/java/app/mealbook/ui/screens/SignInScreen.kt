package app.mealbook.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.mealbook.R
import app.mealbook.sync.ApiResult
import app.mealbook.ui.AppText
import app.mealbook.ui.Card
import app.mealbook.ui.Chip
import app.mealbook.ui.ChipLook
import app.mealbook.ui.HeroCard
import app.mealbook.ui.PillButton
import app.mealbook.ui.PillTone
import app.mealbook.ui.TextButton
import app.mealbook.ui.TextInput
import app.mealbook.ui.failureText
import app.mealbook.ui.rememberApp
import app.mealbook.ui.theme.AppIcons
import app.mealbook.ui.theme.LocalTheme
import app.mealbook.ui.theme.Space
import app.mealbook.ui.theme.TypeVariant
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlinx.coroutines.launch

/**
 * Sign in with Google (Credential Manager), or, while the server runs with DEV_LOGIN, with a
 * made-up name and email for testing. The server address can be changed here, since the phone
 * has to reach the laptop's server before anything else works.
 */
@Composable
fun SignInScreen() {
    val app = rememberApp()
    val t = LocalTheme.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clientId = stringResource(R.string.google_web_client_id)
    val expired by app.session.expired.collectAsStateWithLifecycle()
    val settings by app.settings.values.collectAsStateWithLifecycle()
    var working by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var showTest by rememberSaveable { mutableStateOf(clientId.isBlank()) }
    var editServer by rememberSaveable { mutableStateOf(false) }
    val name = rememberTextFieldState()
    val email = rememberTextFieldState()
    val server = rememberTextFieldState(settings.serverUrl)
    val cancelled = stringResource(R.string.signin_cancelled)
    val noAccount = stringResource(R.string.signin_no_account)
    var failure by remember { mutableStateOf<ApiResult<*>?>(null) }

    fun finish(r: ApiResult<*>) {
        working = false
        if (r !is ApiResult.Ok) failure = r
    }

    fun google() {
        working = true
        error = null
        failure = null
        scope.launch {
            try {
                val request = GetCredentialRequest.Builder()
                    .addCredentialOption(GetSignInWithGoogleOption.Builder(clientId).build())
                    .build()
                val credential = CredentialManager.create(context).getCredential(context, request).credential
                if (credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    finish(app.account.signIn(GoogleIdTokenCredential.createFrom(credential.data).idToken))
                } else {
                    working = false
                    error = credential.type
                }
            } catch (_: GetCredentialCancellationException) {
                working = false
                error = cancelled
            } catch (_: NoCredentialException) {
                working = false
                error = noAccount
            } catch (e: GetCredentialException) {
                working = false
                error = e.message ?: e.type
            }
        }
    }

    fun testSignIn() {
        working = true
        error = null
        failure = null
        scope.launch { finish(app.account.devSignIn(name.text.toString(), email.text.toString())) }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = Space.screen, vertical = Space.lg),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        HeroCard {
            AppText(stringResource(R.string.app_name), variant = TypeVariant.Hero, color = t.c.primaryDark)
            AppText(stringResource(R.string.signin_tagline), color = t.c.primaryDark)
        }
        if (expired) {
            Card { AppText(stringResource(R.string.signin_expired), color = t.c.negative) }
        }
        Card {
            AppText(stringResource(R.string.signin_heading), variant = TypeVariant.CardTitle)
            AppText(stringResource(R.string.signin_why), variant = TypeVariant.Secondary, color = t.c.muted)
            if (clientId.isNotBlank()) {
                PillButton(
                    stringResource(if (working) R.string.signin_working else R.string.signin_google),
                    ::google, Modifier.fillMaxWidth(), icon = AppIcons.User, enabled = !working,
                )
            } else {
                AppText(stringResource(R.string.signin_no_client), variant = TypeVariant.Secondary, color = t.c.muted)
            }
            error?.let { AppText(it, color = t.c.negative) }
            failure?.let { AppText(failureText(it), color = t.c.negative) }
        }
        if (showTest) {
            Card {
                AppText(stringResource(R.string.test_signin), variant = TypeVariant.CardTitle)
                AppText(stringResource(R.string.test_signin_note), variant = TypeVariant.Secondary, color = t.c.muted)
                TextInput(stringResource(R.string.your_name), name, capitalize = true)
                TextInput(stringResource(R.string.email), email, keyboard = KeyboardType.Email, hint = "karim@example.com")
                PillButton(
                    stringResource(if (working) R.string.signin_working else R.string.test_signin_button),
                    ::testSignIn, Modifier.fillMaxWidth(), tone = PillTone.Outline,
                    enabled = !working && name.text.isNotBlank() && email.text.contains('@'),
                )
            }
        } else {
            TextButton(stringResource(R.string.test_signin_show), { showTest = true })
        }
        Card {
            AppText(stringResource(R.string.server_url), variant = TypeVariant.Label, color = t.c.muted)
            if (editServer) {
                TextInput(stringResource(R.string.server_url), server, keyboard = KeyboardType.Uri)
                AppText(stringResource(R.string.server_help), variant = TypeVariant.Secondary, color = t.c.muted)
                PillButton(stringResource(R.string.save), {
                    app.settings.update { it.copy(serverUrl = server.text.toString().trim()) }
                    editServer = false
                }, Modifier.fillMaxWidth(), tone = PillTone.Outline, enabled = server.text.isNotBlank())
            } else {
                AppText(settings.serverUrl, maxLines = 1)
                Chip(stringResource(R.string.change), ChipLook.Mint) { editServer = true }
            }
        }
    }
}
