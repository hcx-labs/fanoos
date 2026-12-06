package app.fanoos.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.CookieManager
import android.webkit.WebView
import app.fanoos.data.Server
import android.webkit.WebResourceResponse
import android.webkit.WebResourceRequest
import android.webkit.WebViewClient
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.fanoos.container
import app.fanoos.data.AuthConfig
import app.fanoos.data.SessionRepository
import app.fanoos.data.friendly
import app.fanoos.ui.components.AmbientGlow
import app.fanoos.ui.components.FanoosLogo
import app.fanoos.ui.components.LanternMark
import kotlinx.coroutines.launch

/** The screening room before the film: warm glow, the lantern, and one thing to do. */
@Composable
private fun AuthBackdrop(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        AmbientGlow(Modifier.fillMaxSize(), strength = 0.22f)
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.widthIn(max = 440.dp).fillMaxWidth()) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) { content() }
            }
        }
    }
}

@Composable
private fun Hero(title: String, subtitle: String) {
    Spacer(Modifier.height(64.dp))
    LanternMark(height = 96.dp, lit = true)
    Spacer(Modifier.height(28.dp))
    Text(title, style = MaterialTheme.typography.displaySmall, textAlign = TextAlign.Center)
    Spacer(Modifier.height(10.dp))
    Text(subtitle, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    Spacer(Modifier.height(36.dp))
}

@Composable
fun SplashScreen() {
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.Center) {
        AmbientGlow(Modifier.fillMaxSize(), strength = 0.16f)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            FanoosLogo(height = 44.dp, lit = true)
            Spacer(Modifier.height(32.dp))
            LoadingIndicator(color = MaterialTheme.colorScheme.primary)
        }
    }
}

/** Primary action with an expressive loading state. */
@Composable
private fun BusyButton(text: String, busy: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled && !busy,
        modifier = Modifier.fillMaxWidth().height(56.dp),
        shapes = ButtonDefaults.shapes(),
    ) {
        AnimatedContent(busy, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "busy") { b ->
            if (b) LoadingIndicator(Modifier.size(28.dp), color = MaterialTheme.colorScheme.primary)
            else Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.size(8.dp))
                Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun ErrorLine(error: String?) {
    AnimatedVisibility(error != null, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
        Text(error ?: "", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 12.dp), textAlign = TextAlign.Center)
    }
}

@Composable
fun ConnectScreen() {
    val session = LocalContext.current.container.session
    val scope = rememberCoroutineScope()
    var address by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val go = {
        val url = session.parseAddress(address)
        if (url == null) error = "Enter your Fanoos server's address."
        else {
            busy = true; error = null
            scope.launch {
                try { session.connect(url) } catch (e: Exception) { error = e.friendly() } finally { busy = false }
            }
        }
    }
    AuthBackdrop {
        Hero("Connect to your server", "Enter the address of your Fanoos server.")
        OutlinedTextField(
            value = address,
            onValueChange = { address = it; error = null },
            label = { Text("Server address") },
            placeholder = { Text("fanoos.example.com") },
            leadingIcon = { Icon(Icons.Rounded.Dns, null) },
            singleLine = true,
            shape = MaterialTheme.shapes.large,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go, autoCorrectEnabled = false),
            keyboardActions = KeyboardActions(onGo = { go() }),
            modifier = Modifier.fillMaxWidth(),
        )
        ErrorLine(error)
        Spacer(Modifier.height(20.dp))
        BusyButton("Connect", busy, enabled = address.isNotBlank(), onClick = { go() })
        Spacer(Modifier.height(24.dp))
        Text(
            "The same address you use in your browser.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(48.dp))
    }
}

@Composable
fun SignInScreen(auth: AuthConfig) {
    val container = LocalContext.current.container
    val session = container.session
    val scope = rememberCoroutineScope()
    var creating by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var sso by remember { mutableStateOf(false) }

    fun submit() {
        busy = true; error = null
        scope.launch {
            try {
                if (creating) session.register(name, email, password) else session.signIn(email, password)
            } catch (e: Exception) {
                error = e.friendly()
            } finally {
                busy = false
            }
        }
    }

    AuthBackdrop {
        Hero(if (creating) "Create account" else "Sign in", if (creating) "Create a Fanoos account on this server." else "Sign in to your Fanoos account.")
        AssistChip(
            onClick = { session.forgetServer() },
            label = { Text(container.server.host) },
            leadingIcon = { Icon(Icons.Rounded.Dns, null, Modifier.size(AssistChipDefaults.IconSize)) },
            trailingIcon = { Icon(Icons.Rounded.Close, "Change server", Modifier.size(AssistChipDefaults.IconSize)) },
            shape = CircleShape,
        )
        Spacer(Modifier.height(24.dp))
        val oidc = auth.oidc
        if (oidc != null) {
            BusyButton("Continue with ${oidc.name}", busy) { sso = true }
            ErrorLine(error)
        } else {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                SegmentedButton(!creating, { creating = false; error = null }, SegmentedButtonDefaults.itemShape(0, 2)) { Text("Sign in") }
                SegmentedButton(creating, { creating = true; error = null }, SegmentedButtonDefaults.itemShape(1, 2)) { Text("Create account") }
            }
            Spacer(Modifier.height(20.dp))
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                AnimatedVisibility(creating) {
                    OutlinedTextField(name, { name = it }, label = { Text("Your name") }, singleLine = true, shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next))
                }
                OutlinedTextField(email, { email = it; error = null }, label = { Text("Email") }, singleLine = true, shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next, autoCorrectEnabled = false))
                OutlinedTextField(
                    password, { password = it; error = null },
                    label = { Text("Password") },
                    supportingText = if (creating) ({ Text("At least 10 characters.") }) else null,
                    singleLine = true, shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth(),
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = { IconButton({ showPassword = !showPassword }) { Icon(if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, "Show password") } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                )
            }
            ErrorLine(error)
            Spacer(Modifier.height(20.dp))
            BusyButton(if (creating) "Create account" else "Sign in", busy, enabled = email.isNotBlank() && password.isNotBlank() && (!creating || name.isNotBlank())) { submit() }
            Spacer(Modifier.height(12.dp))
            OutlinedButton({ sso = true }, Modifier.fillMaxWidth().height(52.dp)) {
                Icon(Icons.Rounded.Key, null, Modifier.size(18.dp))
                Spacer(Modifier.size(8.dp))
                Text("Use the web sign-in")
            }
            Text(
                "Passkeys work in your browser; on the phone, sign in with your password or the web sign-in.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 12.dp),
            )
        }
        Spacer(Modifier.height(48.dp))
    }
    if (sso) {
        WebSignIn(
            start = if (auth.oidc != null) "/api/auth/oidc/start" else "/welcome",
            onDismiss = { sso = false },
            onError = { message -> sso = false; error = message },
            onSession = { cookie ->
                sso = false
                scope.launch { session.adoptWebSession(cookie) }
            },
        )
    }
}

/**
 * The server's own sign-in page in a web view (single sign-on providers, or the web form). When it
 * reaches the app with a session cookie, the cookie moves to the app and the web view closes.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun WebSignIn(start: String, onDismiss: () -> Unit, onError: (String) -> Unit, onSession: (String) -> Unit) {
    val server = LocalContext.current.container.server
    val base = server.baseUrl ?: return
    // The server's public address (PUBLIC_URL) if known: the sign-in callback always returns there.
    val home = server.origin ?: Server.originOf(base)
    var loading by remember { mutableStateOf(true) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column {
                Row(Modifier.fillMaxWidth().statusBarsPadding().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onDismiss) { Icon(Icons.Rounded.Close, "Close") }
                    Text("Sign in to ${server.host}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    if (loading) LoadingIndicator(Modifier.size(32.dp))
                }
                AndroidView(
                    modifier = Modifier.fillMaxSize().navigationBarsPadding().imePadding(),
                    factory = { context ->
                        val cookies = CookieManager.getInstance()
                        cookies.setAcceptCookie(true)
                        // Forget any earlier Fanoos session in the web view (signed out since), or it
                        // would be adopted again. The provider's own session stays, so it's quick.
                        val origins = setOf(home, Server.originOf(base))
                        origins.forEach { cookies.setCookie(it, "${SessionRepository.SESSION_COOKIE}=; Max-Age=0; Path=/") }
                        cookies.flush()
                        // Where the sign-in comes back to; may differ from the address typed in (a proxy).
                        var callbackOrigin: String? = null
                        WebView(context).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            // Some providers refuse embedded browsers by their user agent's "wv" marker.
                            settings.userAgentString = settings.userAgentString.replace("; wv)", ")")
                            cookies.setAcceptThirdPartyCookies(this, true)
                            webViewClient = object : WebViewClient() {
                                override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                                    loading = true
                                    val uri = android.net.Uri.parse(url)
                                    if (uri.path == "/api/auth/oidc/callback") callbackOrigin = "${uri.scheme}://${uri.encodedAuthority}"
                                }

                                override fun onPageFinished(view: WebView, url: String) {
                                    loading = false
                                    val uri = android.net.Uri.parse(url)
                                    val origin = "${uri.scheme}://${uri.encodedAuthority}"
                                    if (origin !in origins && origin != callbackOrigin) return
                                    val path = uri.path ?: ""
                                    when {
                                        // The server's sign-in failed and sent the browser back to its welcome page.
                                        uri.getQueryParameter("sso_error") != null -> onError(ssoError(uri.getQueryParameter("sso_error")!!))
                                        path.startsWith("/api/") || path == "/welcome" -> Unit
                                        else -> {
                                            val cookie = cookies.getCookie(url) ?: return
                                            if ("${SessionRepository.SESSION_COOKIE}=" !in cookie) return
                                            // Learn the public origin, so the app's requests pass the server's origin check.
                                            if (origin != Server.originOf(base)) server.origin = origin
                                            onSession(cookie)
                                        }
                                    }
                                }

                                override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: WebResourceResponse) {
                                    // /api/auth/oidc/start answers with JSON when the provider can't be reached.
                                    val path = request.url.path ?: ""
                                    if (request.isForMainFrame && path.startsWith("/api/auth/oidc/")) {
                                        onError(if (response.statusCode == 404) "Single sign-on isn't enabled on this server." else "Couldn't reach the sign-in provider. Try again in a moment.")
                                    }
                                }
                            }
                            loadUrl(if (start.startsWith("/")) home + start else start)
                        }
                    },
                )
            }
        }
    }
}

private fun ssoError(code: String) = when (code) {
    "denied" -> "Sign-in was cancelled."
    "expired" -> "The sign-in took too long or was started elsewhere. Try again."
    "provider" -> "The sign-in provider returned an error. Try again."
    else -> "Single sign-on didn't work ($code). Ask the server's owner to check the server log."
}

@Composable
fun UnreachableScreen(message: String, onRetry: suspend () -> Unit) {
    val session = LocalContext.current.container.session
    var retrying by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    AuthBackdrop {
        Spacer(Modifier.height(96.dp))
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.size(96.dp)) {
            Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.WifiOff, null, Modifier.size(42.dp), tint = MaterialTheme.colorScheme.onErrorContainer) }
        }
        Spacer(Modifier.height(24.dp))
        Text("Can't reach the server", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(8.dp))
        Text(message, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        Spacer(Modifier.height(28.dp))
        BusyButton("Try again", retrying) {
            retrying = true
            scope.launch { onRetry(); retrying = false }
        }
        TextButton({ session.forgetServer() }, Modifier.padding(top = 8.dp)) { Text("Use a different server") }
    }
}
