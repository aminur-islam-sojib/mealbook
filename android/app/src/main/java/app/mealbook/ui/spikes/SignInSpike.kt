package app.mealbook.ui.spikes

import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import app.mealbook.R
import app.mealbook.ui.AppText
import app.mealbook.ui.Card
import app.mealbook.ui.KeyValueRow
import app.mealbook.ui.PillButton
import app.mealbook.ui.PillTone
import app.mealbook.ui.ScreenHeader
import app.mealbook.ui.digits
import app.mealbook.ui.num
import app.mealbook.ui.theme.AppIcons
import app.mealbook.ui.theme.LocalTheme
import app.mealbook.ui.theme.Space
import app.mealbook.ui.theme.TypeVariant
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlinx.coroutines.launch

private sealed interface SignIn {
    data object Idle : SignIn
    data object Working : SignIn
    data class Done(val name: String, val email: String, val tokenChars: Int, val millis: Long) : SignIn
    data class Failed(val message: String) : SignIn
}

/**
 * Spike S1: Google sign-in with Credential Manager on the test phone. Phase 0 only shows who
 * signed in; from Phase 1 the ID token goes to the server, which checks it with Google.
 */
@Composable
fun SignInSpike(onBack: () -> Unit) {
    val t = LocalTheme.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clientId = stringResource(R.string.google_web_client_id)
    val manager = remember { CredentialManager.create(context) }
    var state by remember { mutableStateOf<SignIn>(SignIn.Idle) }
    val cancelled = stringResource(R.string.signin_cancelled)
    val noAccount = stringResource(R.string.signin_no_account)

    fun signIn() {
        state = SignIn.Working
        scope.launch {
            val started = SystemClock.elapsedRealtime()
            state = try {
                val request = GetCredentialRequest.Builder()
                    .addCredentialOption(GetSignInWithGoogleOption.Builder(clientId).build())
                    .build()
                val credential = manager.getCredential(context, request).credential
                if (credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val google = GoogleIdTokenCredential.createFrom(credential.data)
                    SignIn.Done(
                        name = google.displayName ?: "",
                        email = google.email.orEmpty(),
                        tokenChars = google.idToken.length,
                        millis = SystemClock.elapsedRealtime() - started,
                    )
                } else {
                    SignIn.Failed(credential.type)
                }
            } catch (_: GetCredentialCancellationException) {
                SignIn.Failed(cancelled)
            } catch (_: NoCredentialException) {
                SignIn.Failed(noAccount)
            } catch (e: GetCredentialException) {
                SignIn.Failed("${e.type}: ${e.message ?: ""}")
            } catch (e: Exception) {
                SignIn.Failed(e.toString())
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(stringResource(R.string.signin_title), onBack, stringResource(R.string.back))
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Space.screen)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (clientId.isBlank()) {
                Card { AppText(stringResource(R.string.signin_no_client), color = t.c.negative) }
            }
            when (val s = state) {
                is SignIn.Done -> Card {
                    AppText(stringResource(R.string.signin_ok, num(s.millis)), variant = TypeVariant.CardTitle, color = t.c.primary)
                    KeyValueRow(stringResource(R.string.signin_name), s.name)
                    KeyValueRow(stringResource(R.string.signin_email), s.email)
                    KeyValueRow(stringResource(R.string.signin_token), stringResource(R.string.signin_token_chars, num(s.tokenChars)))
                    AppText(stringResource(R.string.signin_server_note), variant = TypeVariant.Secondary, color = t.c.muted)
                }
                is SignIn.Failed -> Card {
                    AppText(stringResource(R.string.signin_failed, digits(s.message)), color = t.c.negative)
                }
                else -> {}
            }
            PillButton(
                label = stringResource(if (state == SignIn.Working) R.string.signin_working else R.string.signin_button),
                onClick = ::signIn,
                modifier = Modifier.fillMaxWidth(),
                icon = AppIcons.User,
                enabled = clientId.isNotBlank() && state != SignIn.Working,
            )
            if (state is SignIn.Done) {
                PillButton(
                    label = stringResource(R.string.signout),
                    onClick = {
                        scope.launch {
                            try {
                                manager.clearCredentialState(ClearCredentialStateRequest())
                            } catch (_: Exception) {
                                // Nothing to clear is fine.
                            }
                            state = SignIn.Idle
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    tone = PillTone.Outline,
                )
            }
        }
    }
}
