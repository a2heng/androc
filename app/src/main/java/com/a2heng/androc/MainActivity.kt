package com.a2heng.androc

import android.Manifest
import android.app.DownloadManager
import android.app.KeyguardManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.database.Cursor
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.Parcelable
import android.os.SystemClock
import android.provider.OpenableColumns
import android.provider.Settings
import android.text.InputType
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.webkit.CookieManager
import android.webkit.HttpAuthHandler
import android.webkit.JavascriptInterface
import android.webkit.MimeTypeMap
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.a2heng.androc.ui.OpenCodeMobileHost
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.google.android.material.snackbar.Snackbar
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.FileReader
import java.io.FileWriter
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.util.Base64
import java.util.Locale

class MainActivity : AppCompatActivity() {
    companion object {
        /** Repo donde caen los reportes (issues): el proyecto propio. */
        private const val REPORT_REPO = "a2heng/androc"

        const val ACTION_INSTALL_APK = "com.a2heng.androc.INSTALL_APK"
        private const val HOST = "127.0.0.1"
        private val PORT = BuildConfig.SERVER_PORT
        private val URL = "http://" + HOST + ":" + PORT
        private const val MAX_SHARE_BYTES = 50L * 1024 * 1024
        private const val MAX_SHARE_TOTAL_BYTES = 100L * 1024 * 1024
        private const val MAX_SHARE_FILES = 10
        private const val SETUP_BLOCK =
            ": oc-setup; echo '[1/3] Permiso externo...'; echo \"HOME=\$HOME\"; mkdir -p ~/.termux ~/.opencode-android;" +
                " grep -qi '^allow-external-apps *= *true' ~/.termux/termux.properties 2>/dev/null" +
                " || echo 'allow-external-apps = true' >> ~/.termux/termux.properties;" +
                " echo setup-ok; grep -i '^allow-external-apps' ~/.termux/termux.properties;" +
                " echo '[2/3] Config autoupdate...'; F=~/.config/opencode/opencode.jsonc; mkdir -p ~/.config/opencode;" +
                " [ -f \"\$F\" ] || echo '{}' > \"\$F\"; cp \"\$F\" \"\$F.bak\";" +
                " ls -l \"\$F\" && echo config-ok || echo config-FALLO-no-se-creo;" +
                " if grep -q '\"autoupdate\"' \"\$F\"; then sed -i -E 's/\"autoupdate\"([[:space:]]*:[[:space:]]*)(true|false|\"[^\"]*\"|[0-9.]+)/\"autoupdate\"\\1false/' \"\$F\";" +
                " elif grep -q '{[[:space:]]*}' \"\$F\"; then sed -i -E 's/\\{[[:space:]]*\\}/{\\n  \"autoupdate\": false\\n}/' \"\$F\";" +
                " else sed -i '1s/{/&\\n  \"autoupdate\": false,/' \"\$F\"; fi;" +
                " grep '\"autoupdate\"' \"\$F\""

        /** Setup para moviles SIN root: igual que el normal + instala opencode si falta.
         *  Sin termux-reload-settings dentro: reinicia Termux y mataria este mismo script.
         *  Al acabar: cerrar Termux del todo y reabrirlo para aplicar el permiso. */
        private const val SETUP_NOROOT = SETUP_BLOCK +
            "; echo '[2/3b] almacenamiento (acceso a archivos de Termux, te lo pedira)...';" +
            " command -v termux-setup-storage >/dev/null 2>&1" +
            " && (termux-setup-storage 2>&1 | tail -2; echo storage-pedido)" +
            " || echo storage-saltado-sin-comando;" +
            " ls ~/storage 2>/dev/null | head -3" +
            "; echo '[3/3] opencode actual (espejo auto + instala, tarda minutos)...';" +
            " S=\$PREFIX/etc/apt/sources.list; [ -f \"\$S\" ] && cp \"\$S\" \"\$S.bak\" 2>/dev/null;" +
            " for M in https://packages.termux.dev/apt/termux-main https://packages-cf.termux.dev/apt/termux-main https://grimler.se/termux/termux-main https://mirror.fcix.net/termux/termux-main;" +
            " do echo \"probando espejo \$M ...\"; echo \"deb \$M stable main\" > \"\$S\";" +
            " if apt-get update >/dev/null 2>&1; then echo \"espejo-ok: \$M\"; break; fi; done;" +
            " grep -h \"^deb \" \"\$S\";" +
            " echo '[3/3b] reparando base (corte anterior dejo curl roto)...';" +
            " export DEBIAN_FRONTEND=noninteractive;" +
            " dpkg --configure -a;" +
            " apt-get install -y -f -o Dpkg::Options::=--force-confdef -o Dpkg::Options::=--force-confold;" +
            " apt-get install -y curl openssl ca-certificates -o Dpkg::Options::=--force-confdef -o Dpkg::Options::=--force-confold;" +
            " curl --version 2>&1 | head -1;" +
            " dpkg -s opencode >/dev/null 2>&1 && apt-get remove -y opencode;" +
            " curl -fSL https://raw.githubusercontent.com/Thr45hx/opencode-termux-native/main/install.sh -o ~/.opencode-android/oc-install.sh && ls -l ~/.opencode-android/oc-install.sh;" +
            " sed -i 's/pkg install -y/pkg install -y -o Dpkg::Options::=--force-confdef -o Dpkg::Options::=--force-confold/g' ~/.opencode-android/oc-install.sh;" +
            " grep -c force-confdef ~/.opencode-android/oc-install.sh; bash ~/.opencode-android/oc-install.sh;" +
            " command -v opencode; opencode --version 2>&1 | head -1; echo setup-noroot-ok\n"
    }

    private lateinit var web: WebView

    /** Se lee desde el hilo del WebView y desde la UI: mapa concurrente. */
    private val scriptCache = java.util.concurrent.ConcurrentHashMap<String, String>()
    private lateinit var boxContent: View
    private lateinit var cardWeb: MaterialCardView
    private lateinit var txtStatus: TextView
    private lateinit var txtLog: TextView
    private lateinit var statusDot: View
    private lateinit var progress: LinearProgressIndicator
    private lateinit var btnStart: MaterialButton
    private lateinit var btnOpen: MaterialButton
    private lateinit var fabControls: FloatingActionButton
    private var fabRestoreTries = 0
    private var splash: View? = null
    private var splashStatus: TextView? = null
    private var splashRetry: MaterialButton? = null
    private var pendingRetry: Runnable? = null
    private var retryAttempt = 0
    private var splashDone = false
    private var splashStart = 0L
    private var pendingSplashSnack: String? = null
    private var fullscreen = false
    private var urlLoading = false

    /** Ya se intento recargar para que /oc-early.js entre antes del paquete. */
    private var earlyReloadTried = false
    private var advancedOpen = false
    private var serverOpen = false

    /** Avisos del agente: solo suenan si NO miras el chat. */
    private var appForeground = false
    private var agentNotifId = 100
    private var pendingShare: PendingShare? = null
    private var shareDialog: BottomSheetDialog? = null
    private var shareSessionPicker: BottomSheetDialog? = null
    private var shareOpening = false
    private var shareFlowActive = false
    private val shareServerLock = Object()

    @Volatile
    private var shareServerStarting = false

    @Volatile
    private var shareServerStartFailed = false

    @Volatile
    private var shareTargetSessionId: String? = null
    private var shareTargetSessionTitle: String? = null
    private var shareSessionNameView: TextView? = null
    private var shareSessionSubView: TextView? = null
    private var shareInstructionView: EditText? = null
    private var shareSendButton: MaterialButton? = null
    private val shareSessions = ArrayList<ShareSession>()
    private var shareSessionsLoading = false

    @Volatile
    private var shareSessionsGeneration = 0
    private lateinit var notifPermLauncher: ActivityResultLauncher<String>
    private lateinit var storagePermLauncher: ActivityResultLauncher<String>

    /** Compartir en espera de que el usuario conceda acceso a archivos. */
    private var pendingStorageShare: PendingShare? = null
    private var pendingStorageInstruction: String? = null
    private var pendingStorageSessionId: String? = null

    /** Ya se pidio el permiso legacy en este arranque (si lo deniega, se
     *  comparte igual desde la carpeta privada de la app). */
    private var storageShareAsked = false
    private var notifPermTried = false

    /** El aviso de notificaciones ya tiene respuesta (para encadenar el salto a
     *  Ajustes sin que los dos dialogos se pisen). */
    private var notifPermAnswered = false

    /** Arranque del servidor en curso (evita lanzar dos a la vez). */
    private var starting = false

    /** Se acaba de abrir Ajustes a pedir el permiso de archivos: al volver
     *  hay que mirar si lo han dado o no. */
    private var filesAskPending = false

    /** Permiso de "todos los archivos": en Android 11+ no hay dialogo, hay que
     *  llevar al usuario al ajuste de la app. Se pide solo una vez por sesion. */
    private var filesPermTried = false

    /** Arranque del servidor en espera: el usuario esta en Ajustes dando el
     *  permiso de archivos; al volver se arranca solo. */
    private var pendingStartAfterPerms = false

    /** El usuario fue a Magisk a conceder root: al volver se comprueba solo. */
    private var rootGrantPending = false

    /** Dialogo de Opciones abierto, para reflejar el root al volver de Magisk. */
    private var optionsDialog: AlertDialog? = null
    private lateinit var lockLauncher: ActivityResultLauncher<Intent>

    /** Desbloqueo ya pasado en esta vida de la app (el bloqueo se pide una vez). */
    private var unlockedRun = false
    private var pendingUnlock: Runnable? = null
    private val progressHandler = Handler(Looper.getMainLooper())
    private var progressTick: Runnable? = null
    private var updating = false
    private var updateStart = 0L
    private var lastStage = -1
    private var lastMbQ = -1

    /** Aviso de update: el boton Actualizar solo existe si hay update real
     *  (instalada < ultima de GitHub). Sin update, desaparece. */
    private var updatePending = false
    private var updateInstallable = true
    private var updInstalled = ""
    private var updLatest = ""

    /** Aviso de update del launcher: release con APK mas nuevo que esta version. */
    private var appUpdatePending = false
    private var appUpdTag = ""
    private var appUpdUrl = ""

    /** Diagnostico del ultimo chequeo (solo al Registro, nunca aviso). */
    private val updDbg = StringBuilder()
    private var filePathCallback: ValueCallback<Array<Uri>>? = null
    private lateinit var fileChooserLauncher: ActivityResultLauncher<Intent>

    /** Explorador de archivos del menu flotante y su selector de destino. */
    private var filesSheet: FilesSheet? = null
    private lateinit var exportLauncher: ActivityResultLauncher<Intent>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppLog.init(this)
        // Inmersivo desde el primer fotograma: si las barras se ocultan despues,
        // la ventana cambia de tamano y se ve un "mini zoom" al entrar al chat.
        enterImmersive()
        setContentView(R.layout.activity_main)

        web = findViewById(R.id.webView)
        handleLaunchIntent(intent)
        boxContent = findViewById(R.id.boxContent)
        cardWeb = findViewById(R.id.cardWeb)
        txtStatus = findViewById(R.id.txtStatus)
        txtLog = findViewById(R.id.txtLog)
        statusDot = findViewById(R.id.statusDot)
        progress = findViewById(R.id.progress)
        fabControls = findViewById(R.id.fabControls)
        fabControls.setOnClickListener { showControlsMenu(fabControls) }
        // Mini-boton arrastrable: un toque abre Controles, arrastrar lo mueve
        // y la posicion se guarda.
        val slop = ViewConfiguration.get(this).scaledTouchSlop
        fabControls.setOnTouchListener(object : View.OnTouchListener {
            var dx = 0f
            var dy = 0f
            var dragging = false

            override fun onTouch(v: View, e: MotionEvent): Boolean {
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        dx = v.x - e.rawX
                        dy = v.y - e.rawY
                        dragging = false
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        var nx = e.rawX + dx
                        var ny = e.rawY + dy
                        val p = v.parent as View
                        nx = Math.max(0f, Math.min(nx, (p.width - v.width).toFloat()))
                        ny = Math.max(0f, Math.min(ny, (p.height - v.height).toFloat()))
                        if (Math.abs(nx - v.x) + Math.abs(ny - v.y) > slop) {
                            dragging = true
                        }
                        if (dragging) {
                            v.x = nx
                            v.y = ny
                        }
                        return true
                    }
                    MotionEvent.ACTION_UP -> {
                        if (dragging) {
                            getSharedPreferences("app", Context.MODE_PRIVATE).edit()
                                .putFloat("fab_x", v.x)
                                .putFloat("fab_y", v.y).apply()
                        } else {
                            v.performClick()
                        }
                        return true
                    }
                    MotionEvent.ACTION_CANCEL -> return true
                    else -> return true
                }
            }
        })
        fabControls.post { restoreFabPos() }

        // Splash de entrada: logo con pop + contenido que entra desde abajo.
        // Tapa el arranque (servidor frio, primera pintura del WebView) para
        // que no se vea el salto brusco del panel al chat.
        splash = findViewById(R.id.splash)
        splashStatus = findViewById(R.id.splashStatus)
        val retry = findViewById<MaterialButton>(R.id.splashRetry)
        splashRetry = retry
        retry.setOnClickListener { retryStartupNow() }
        splashStart = SystemClock.uptimeMillis()
        boxContent.alpha = 0f
        boxContent.translationY = 24f
        val splashLogo = findViewById<ImageView>(R.id.splashLogo)
        splashLogo.scaleX = 0.7f
        splashLogo.scaleY = 0.7f
        splashLogo.alpha = 0f
        splashLogo.animate().scaleX(1f).scaleY(1f).alpha(1f)
            .setDuration(450).setInterpolator(OvershootInterpolator(1.2f)).start()
        findViewById<View>(R.id.splashTitle).alpha = 0f
        findViewById<View>(R.id.splashTitle).animate().alpha(1f).setStartDelay(120)
            .setDuration(350).start()
        val splashHandler = Handler(Looper.getMainLooper())
        if (LocalRuntime.available(this)) {
            // Runtime local: el splash (logo + cargando) aguanta hasta que el
            // chat este dentro. Si el servidor no llega, se queda en el splash
            // con Reintentar y reintentos automaticos (nunca el panel).
            splashHandler.postDelayed({
                if (!splashDone && !serverOpen) {
                    startupFailed(T("El agente no respondio. Seguimos intentando...",
                        "The agent did not answer. Still trying..."))
                }
            }, 120000)
        } else {
            // Sin servidor: entra al panel con animacion (no se queda colgado).
            splashHandler.postDelayed({
                if (!splashDone && web.url == null) hideSplash()
            }, 2500)
            // Seguridad: nunca dejar el splash clavado.
            splashHandler.postDelayed({
                if (!splashDone) hideSplash()
            }, 9000)
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (fullscreen && !chatOnly()) setFullscreen(false)
                else if (web.canGoBack()) web.goBack()
                else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })

        val toolbar = findViewById<MaterialToolbar>(R.id.toolbar)
        val boxAdvanced = findViewById<View>(R.id.boxAdvanced)
        toolbar.setOnMenuItemClickListener { item ->
            if (item.itemId == R.id.action_controls) {
                advancedOpen = !advancedOpen
                boxAdvanced.visibility = if (advancedOpen) View.VISIBLE else View.GONE
                true
            } else if (item.itemId == R.id.action_lang) {
                toggleLang()
                true
            } else {
                false
            }
        }

        pendingShare = parseShareIntent(intent)
        val firstShare = pendingShare
        if (firstShare == null) {
            autoOpenIfRunning()
        } else {
            Handler(Looper.getMainLooper()).postDelayed({ showShareDialog() }, 700)
        }

        applyLang()

        // Si el movil tiene root, se pide su permiso de su al abrir (Magisk/
        // KernelSU muestran su dialogo normal). Denegado no se vuelve a pedir.
        if (RootShell.available() && RootShell.enabled(this)) {
            Thread({
                if (RootShell.request(this)) LocalRuntime.ensureSdcardMount(this)
            }, "su-request").start()
        }

        val s = web.settings
        s.javaScriptEnabled = true
        // La UI web (v2) usa APIs recientes; un WebView sin actualizar es la
        // causa habitual de "出了点问题". Se deja su version en el log para
        // poder diagnosticarlo desde un issue.
        try {
            val engine = java.util.regex.Pattern
                .compile("Chrome/[0-9.]+").matcher(s.userAgentString)
            Log.d("OpenCode", "webview " + (if (engine.find()) engine.group() else "desconocido"))
        } catch (ignored: Exception) {
        }
        // La UI de opencode es de escritorio: permitir pellizcar para ampliar
        // vistas apretadas (ajustes, diffs). Sin botones en pantalla.
        s.setSupportZoom(true)
        s.builtInZoomControls = true
        s.displayZoomControls = false
        s.domStorageEnabled = true
        s.loadWithOverviewMode = true
        s.useWideViewPort = true
        s.allowFileAccessFromFileURLs = false
        s.allowUniversalAccessFromFileURLs = false
        s.allowFileAccess = false
        s.allowContentAccess = false
        s.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        // Servimos desde localhost: la cache no ahorra nada y una entrada a
        // medias dejaba la pagina en negro. Red siempre + purga unica.
        s.cacheMode = WebSettings.LOAD_NO_CACHE
        web.clearCache(true)
        // Avisos del agente: la web cree que crea Notification; el puente avisa a Android.
        web.addJavascriptInterface(NotifBridge(), "ocNotify")
        // El interruptor de permisos de la web (Settings > General) manda al nuestro global.
        web.addJavascriptInterface(ConfigBridge(), "ocConfig")
        // Depuracion remota del WebView solo en APK debuggable (nunca en release).
        if ((applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            WebView.setWebContentsDebuggingEnabled(true)
        }
        web.webViewClient = object : WebViewClient() {
            /**
             * La SPA carga su paquete al final del body. Para que el cache de
             * /provider y el arreglo de git existan antes, se sirve el HTML
             * con un <script src="/oc-early.js"> extra. La CSP permite
             * scripts same-origin, asi que no hace falta 'unsafe-inline'.
             */
            override fun shouldInterceptRequest(view: WebView,
                                                 request: WebResourceRequest): WebResourceResponse? {
                try {
                    val u = request.url
                    val path = u.path
                    if (request.isForMainFrame) {
                        Log.d("OpenCode", "main intercept " + path + " (" + u + ")")
                    }
                    if (path == null) return null
                    // Dejar pasar el pairing y la API: si se sirve el index
                    // de la SPA en /auth/connect/<code>, no se crea la cookie
                    // y la UI v2 queda en "Unrecognised route".
                    if (path.startsWith("/auth/") || path.startsWith("/api/")) {
                        return null
                    }
                    if ("/oc-corejs.js" == path || "/oc-early.js" == path) {
                        // Los dos scripts previos al paquete de la SPA: los
                        // polyfills (core-js) y el launcher.
                        val name = path.substring(1)
                        val js = assetScript(name).toByteArray(StandardCharsets.UTF_8)
                        val h = HashMap<String, String>()
                        h["Cache-Control"] = "no-store"
                        return WebResourceResponse("application/javascript", "utf-8",
                            200, "OK", h, ByteArrayInputStream(js))
                    }
                    if (!request.isForMainFrame) return null
                    if (!"GET".equals(request.method, ignoreCase = true)) return null
                    val host = u.host
                    if (!(HOST == host || "localhost".equals(host, ignoreCase = true))) return null
                    // Solo documentos HTML: "/" y rutas SPA sin extension.
                    val last = path.substring(path.lastIndexOf('/') + 1)
                    if (last.contains(".")) return null
                    val q = u.encodedQuery
                    val doc = fetchIndexDoc(path + if (q == null) "" else "?" + q) ?: return null
                    val html = injectEarlyScript(doc.html)
                    val h = HashMap<String, String>()
                    h["Cache-Control"] = "no-store"
                    if (doc.csp != null && doc.csp.isNotEmpty()) {
                        h["Content-Security-Policy"] = doc.csp
                    }
                    return WebResourceResponse("text/html", "utf-8",
                        200, "OK", h,
                        ByteArrayInputStream(html.toByteArray(StandardCharsets.UTF_8)))
                } catch (e: Exception) {
                    log("early intercept: " + e)
                    return null
                }
            }

            override fun onPageFinished(view: WebView, url: String?) {
                super.onPageFinished(view, url)
                urlLoading = false
                // The first main frame is /auth/connect/<code>, which must not
                // be intercepted (it sets the session cookie). WebView does not
                // call shouldInterceptRequest again for its 302 target, so
                // /oc-early.js was never injected. Load "/" once more; now the
                // cookie exists and the interceptor can rewrite the HTML.
                // Se comprueba en cada carga: si el script solo pudo entrar
                // tarde se recarga una vez (earlyReloadTried evita bucles).
                if (url != null && url.startsWith(URL) && url.indexOf("/auth/") < 0) {
                    checkEarlyScript(view, url)
                }
                watchUiReady()
                injectEdgeCss()
                flattenViewportFrame()
                scheduleFootbar()
                bridgeNotifications()
                redirectHelpToIssues()
                rebrandDesktopToMobile()
                shimAutoAccept()
                hideShortcutsSettings()
                shimUsageTap()
            }

            override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
                super.doUpdateVisitedHistory(view, url, isReload)
                // La web es SPA: al navegar (lista -> chat) no hay recarga.
                // Los demas shims viven en observadores; aqui solo hay que
                // reponer la barra del sidebar y el CSS (idempotente).
                injectEdgeCss()
                scheduleFootbar()
            }

            override fun onReceivedError(view: WebView, request: WebResourceRequest?,
                                         error: WebResourceError?) {
                super.onReceivedError(view, request, error)
                if (request != null && !request.isForMainFrame) return
                // Sin esto, entrar con el servidor a medias dejaba la pagina en blanco
                // para siempre (getUrl ya no es null y nada reintentaba).
                urlLoading = false
                serverOpen = false
                refreshActionButtons()
                setDot(false)
                setFullscreen(false)
                txtStatus.setText(T("Servidor no responde: reintentando",
                    "Server not answering: retrying"))
                log("WebView error (sin blanco): " +
                    (if (error == null) "?" else error.description.toString()))
                if (chatOnly()) {
                    if (!splashDone) {
                        startupFailed(T("Sin conexion con el agente. Reintentando...",
                            "No connection to the agent. Retrying..."))
                    } else {
                        snack(T("Sin conexion con el agente", "No connection to the agent"))
                        Handler(Looper.getMainLooper()).postDelayed({
                            if (!isFinishing && !urlLoading) loadChatUrl()
                        }, 2500)
                    }
                } else {
                    snack(T("Servidor no responde", "Server not answering"))
                    hideSplash()
                }
            }

            override fun onReceivedHttpAuthRequest(view: WebView, handler: HttpAuthHandler,
                                                  host: String?, realm: String?) {
                if (host != null && (host == HOST
                        || "localhost".equals(host, ignoreCase = true)
                        || host.startsWith(HOST + ":"))) {
                    handler.proceed("opencode", LocalRuntime.serverPassword(this@MainActivity))
                } else {
                    super.onReceivedHttpAuthRequest(view, handler, host, realm)
                }
            }

            override fun shouldOverrideUrlLoading(view: WebView,
                                                 request: WebResourceRequest): Boolean {
                val u = request.url
                val host = u.host
                val local = "127.0.0.1" == host || "localhost".equals(host, ignoreCase = true)
                val httpOk = "http".equals(u.scheme, ignoreCase = true)
                    && (u.port == PORT || u.port == -1)
                if (local && httpOk) return false
                var target = u
                try {
                    Log.d("OpenCode", "ext-url: " + u)
                } catch (ignored: Exception) {
                }
                val h = host?.lowercase(Locale.ROOT) ?: ""
                val p = u.path?.lowercase(Locale.ROOT) ?: ""
                val discordHost = h == "discord.gg" || h.endsWith(".discord.gg")
                    || h == "discord.com" || h.endsWith(".discord.com")
                // El Help de la web no va directo a Discord: pasa por opencode.ai
                // (p. ej. /discord), que redirige al invite. Se pilla por el path.
                val discordViaSite = (h == "opencode.ai" || h.endsWith(".opencode.ai"))
                    && (p.contains("discord") || p.contains("feedback"))
                if (discordHost || discordViaSite) {
                    // El Help de la web apunta al Discord de opencode (upstream):
                    // el soporte del launcher vive en nuestros issues.
                    target = Uri.parse("https://github.com/" + REPORT_REPO + "/issues")
                    log("Help redirigido a issues del launcher")
                }
                try {
                    val ext = Intent(Intent.ACTION_VIEW, target)
                    ext.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    view.context.startActivity(ext)
                    log("Abierta en navegador: " + u)
                } catch (e: Exception) {
                    log("URL externa bloqueada (sin navegador): " + u)
                }
                return true
            }
        }

        fileChooserLauncher = registerForActivityResult(
            ActivityResultContracts.StartActivityForResult()
        ) { result ->
            val callback = filePathCallback ?: return@registerForActivityResult
            var uris: Array<Uri>? = null
            val data = result.data
            if (result.resultCode == RESULT_OK && data != null) {
                val clip = data.clipData
                if (clip != null) {
                    val n = clip.itemCount
                    uris = Array(n) { i -> clip.getItemAt(i).uri }
                } else if (data.data != null) {
                    uris = arrayOf(data.data!!)
                }
            }
            callback.onReceiveValue(uris)
            filePathCallback = null
        }

        notifPermLauncher = registerForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { granted ->
            notifPermAnswered = true
            log(if (granted) "Avisos activados: sonara al terminar el agente."
            else "Avisos denegados: no sonara al terminar el agente.")
            // Encadenado: primero el aviso de notificaciones, despues el
            // salto a Ajustes para el permiso de archivos.
            if (LocalRuntime.available(this) && !hasAllFilesAccess()) {
                askAllFilesAccess()
            }
        }
        storagePermLauncher = registerForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { granted ->
            // Concedido: Descargas publicas. Denegado: se comparte
            // igual desde la carpeta externa privada de la app.
            val share = pendingStorageShare
            if (share != null) {
                val instruction = pendingStorageInstruction
                val sid = pendingStorageSessionId
                pendingStorageShare = null
                pendingStorageInstruction = null
                pendingStorageSessionId = null
                startShareSend(share, instruction, sid)
            } else if (!granted) {
                snack(T("Sin acceso a Descargas: se usa la carpeta privada",
                    "No Downloads access: using the private folder"))
            }
        }
        lockLauncher = registerForActivityResult(
            ActivityResultContracts.StartActivityForResult()
        ) { r ->
            if (r.resultCode == RESULT_OK) {
                unlockedRun = true
                val p = pendingUnlock
                if (p != null) {
                    pendingUnlock = null
                    p.run()
                }
            } else {
                snack(T("Bloqueado: sin desbloqueo no hay chat",
                    "Locked: no unlock, no chat"))
            }
        }
        exportLauncher = registerForActivityResult(
            ActivityResultContracts.StartActivityForResult()
        ) { r ->
            filesSheet?.onExportResult(r.resultCode, r.data)
        }
        if (Build.VERSION.SDK_INT >= 33
            && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
            && !getSharedPreferences("app", Context.MODE_PRIVATE)
                .getBoolean("notif_perm_asked", false)) {
            getSharedPreferences("app", Context.MODE_PRIVATE).edit()
                .putBoolean("notif_perm_asked", true).apply()
            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        // Android 8-10: sin READ/WRITE_EXTERNAL_STORAGE el agente no puede
        // leer /sdcard y el envio a Descargas falla. En Android 11+ lo cubre
        // "todos los archivos"; en Android 10 se usa la carpeta privada si
        // el sistema no concede almacenamiento legacy.
        if (Build.VERSION.SDK_INT >= 23 && Build.VERSION.SDK_INT <= 29
            && ContextCompat.checkSelfPermission(this,
                Manifest.permission.WRITE_EXTERNAL_STORAGE)
            != PackageManager.PERMISSION_GRANTED
            && !getSharedPreferences("app", Context.MODE_PRIVATE)
                .getBoolean("storage_perm_asked", false)) {
            getSharedPreferences("app", Context.MODE_PRIVATE).edit()
                .putBoolean("storage_perm_asked", true).apply()
            storagePermLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
        // Runtime local: se pide tambien el acceso a archivos la primera vez, en
        // vez de dejar que el usuario lo descubra cuando algo falla. Se abre
        // ya, sin esperar: el hilo principal se ocupa en un par de segundos.
        // Si el aviso de notificaciones sigue en pantalla, el salto a Ajustes
        // espera a que el usuario conteste (si no, se pisan los dos dialogos).
        if (LocalRuntime.available(this) && !hasAllFilesAccess()
            && !getSharedPreferences("app", Context.MODE_PRIVATE)
                .getBoolean("files_perm_asked", false)) {
            getSharedPreferences("app", Context.MODE_PRIVATE).edit()
                .putBoolean("files_perm_asked", true).apply()
            if (!notifDialogPending()) askAllFilesAccess()
        }

        web.webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(view: WebView, callback: ValueCallback<Array<Uri>>?,
                                          params: FileChooserParams): Boolean {
                filePathCallback?.onReceiveValue(null)
                filePathCallback = callback
                try {
                    val content = Intent(Intent.ACTION_GET_CONTENT)
                    content.addCategory(Intent.CATEGORY_OPENABLE)
                    val accept = params.acceptTypes
                    content.type = if (accept != null && accept.isNotEmpty() && accept[0] != null
                        && accept[0].isNotEmpty()) accept[0] else "*/*"
                    content.putExtra(Intent.EXTRA_ALLOW_MULTIPLE,
                        params.mode == FileChooserParams.MODE_OPEN_MULTIPLE)
                    content.putExtra(Intent.EXTRA_LOCAL_ONLY, true)
                    fileChooserLauncher.launch(Intent.createChooser(content, "Elegir archivo"))
                } catch (e: Exception) {
                    filePathCallback = null
                    log("Selector de archivos no disponible: " + e.message)
                    return false
                }
                return true
            }
        }

        btnStart = findViewById(R.id.btnStart)
        btnOpen = findViewById(R.id.btnOpen)
        // Hasta saber si hay root no se arranca (evita la via equivocada).
        btnStart.isEnabled = false
        btnOpen.setOnClickListener { enterChatBlocking() }
        val btnClear = findViewById<MaterialButton>(R.id.btnClear)

        btnClear.setOnClickListener { txtLog.setText("") }

        val btnCopy = findViewById<MaterialButton>(R.id.btnCopy)
        btnCopy.setOnClickListener {
            try {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val all = txtLog.text.toString()
                cm.setPrimaryClip(ClipData.newPlainText("opencode-log", all))
                snack(if (all.trim().isEmpty()) T("Registro vacio, nada que copiar", "Log empty, nothing to copy")
                else T("Registro copiado (", "Log copied (") + all.length +
                    T(" caracteres), pegalo aqui", " chars), paste it here"))
            } catch (e: Exception) {
                snack(T("No se pudo copiar", "Could not copy"))
            }
        }

        // El boton va oscurecido hasta que los 5 pasos esten en verde
        // (refreshStepStatus): deshabilitado no responde al toque, sin dialogos.
        btnStart.setOnClickListener { startServerSequence() }
        val btnRestart = findViewById<MaterialButton>(R.id.btnRestart)
        btnRestart.setOnClickListener { restartServer() }
        val btnStop = findViewById<MaterialButton>(R.id.btnStop)
        btnStop.setOnClickListener { stopServer() }

        log("Pulsa Iniciar y abrir. Si el servidor ya corre, entras directo al chat.")
        // Next: no existe panel. Se oculta todo lo que no sea el chat; el
        // arranque vive en el splash y los fallos se reintentan ahi.
        if (chatOnly()) applyChatOnlyChrome()
        // El vigia sobrevive solo hasta reiniciar: rearmarlo siempre (si esta OFF no hace nada).
        ServerWatch.arm(this)
        // Chequeo diario de updates aunque la app este cerrada (solo avisa).
        ServerWatch.armUpdateCheck(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLaunchIntent(intent)
        val share = parseShareIntent(intent)
        if (share != null) {
            pendingShare = share
            showShareDialog()
        }
    }

    private fun handleLaunchIntent(intent: Intent?) {
        if (intent == null || ACTION_INSTALL_APK != intent.action) return
        // Se limpia para que rotar/recrear la Activity no reabra el instalador.
        intent.action = null
        web.postDelayed({ installAppUpdate() }, 700)
    }

    override fun onPause() {
        appForeground = false
        saveFabPos()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        appForeground = true
        web.onResume()
        web.resumeTimers()
        checkStatus(false)
        checkForUpdate(false)
        checkLauncherUpdate(false)
        // Al volver de Ajustes/Termux se recalculan los pasos: la tira de
        // estados y el oscurecido de Iniciar quedan al dia solos.
        // Si el usuario fue a Ajustes a dar el permiso de archivos, el arranque
        // que se quedo esperando continua solo.
        if (filesAskPending) {
            filesAskPending = false
            if (!hasAllFilesAccess()) {
                // Denegado: el splash explica y ofrece reintentar.
                pendingStartAfterPerms = false
                starting = false
                startupFailed(T("Falta 'todos los archivos' para arrancar el agente",
                    "All files access is needed to start the agent"))
            }
        }
        if (pendingStartAfterPerms && hasAllFilesAccess()) onAllFilesAccessReady()
        // Volvemos de Magisk: comprobar si ya concedio el root. Magisk 31+ no
        // pregunta solo, asi que el primer intento suele quedar denegado.
        if (rootGrantPending) {
            rootGrantPending = false
            Thread({
                val ok = RootShell.request(this)
                if (ok) LocalRuntime.ensureSdcardMount(this)
                runOnUiThread {
                    val reopen = optionsDialog?.isShowing == true
                    if (reopen) optionsDialog?.dismiss()
                    snack(if (ok) T("Root concedido", "Root granted")
                    else T("Aun sin permiso: Magisk > Superuser > + > OpenCode",
                        "Still no permission: Magisk > Superuser > + > OpenCode"))
                    if (reopen) showOptionsDialog()
                }
            }, "su-recheck").start()
        }
        // Si el usuario fue a Ajustes a dar acceso a archivos, el envio que
        // quedo esperando continua solo al volver.
        val waitingShare = pendingStorageShare
        if (waitingShare != null && hasShareStorage()) {
            val instruction = pendingStorageInstruction
            val sid = pendingStorageSessionId
            pendingStorageShare = null
            pendingStorageInstruction = null
            pendingStorageSessionId = null
            startShareSend(waitingShare, instruction, sid)
        }
        // Runtime local: si el servidor no esta, se levanta solo al abrir la app
        // y se entra al chat en cuanto responde.
        if (LocalRuntime.available(this) && pendingShare == null && !serverOpen && !starting
            && !isPortOpen() && hasAllFilesAccess()) {
            autoOpenIfRunning()
        }
    }

    /** Paso 1 automatico: baja de GitHub el APK de Termux para esta ABI y abre el instalador. */
    /** Vigila la descarga: barra con % real, reanuda tras reinicios y avisa fallos. */
    /** Devuelve true si la descarga termino (bien o mal). */
    private fun mbText(bytes: Long): String {
        return String.format(Locale.US, "%.1f MB", bytes / 1048576.0)
    }

    private fun dlReasonText(reason: Int): String {
        return when (reason) {
            DownloadManager.ERROR_FILE_ERROR ->
                "no se pudo guardar el archivo (espacio o permiso)"
            DownloadManager.ERROR_INSUFFICIENT_SPACE ->
                "sin espacio en el movil"
            DownloadManager.ERROR_DEVICE_NOT_FOUND ->
                "almacenamiento no disponible"
            DownloadManager.ERROR_HTTP_DATA_ERROR ->
                "corte de red durante la descarga"
            DownloadManager.ERROR_UNHANDLED_HTTP_CODE ->
                "GitHub respondio raro (http)"
            DownloadManager.ERROR_TOO_MANY_REDIRECTS ->
                "demasiadas redirecciones"
            DownloadManager.ERROR_CANNOT_RESUME ->
                "descarga interrumpida y no reanudable: reintenta"
            else ->
                if (reason in 400..599) "HTTP " + reason + " en GitHub"
                else "motivo " + reason
        }
    }

    /** Abre el instalador del sistema con el APK bajado (via FileProvider). */
    /** Guia de descarga segun el chip del movil: cada APK de GitHub vale solo para su ABI. */
    /** Paso 2 de la guia: copia el setup (instala opencode si falta) y abre Termux. */
    /** Lleva al permiso de overlay DE TERMUX (sesiones visibles por intent).
     *  OJO: Termux sideloaded trae "ajustes restringidos" y el overlay no se deja
     *  activar hasta liberarlo en su info (menu tres puntos). Se guia en orden. */
    /** Lleva a la info de ESTA app para activar "Run commands in Termux environment". */
    private fun openAppInfo() {
        try {
            val i = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + packageName))
            startActivity(i)
            snack(T("Activa el permiso y vuelve", "Enable the permission and come back"))
            log("Activa: Permisos > Run commands in Termux environment. Luego vuelve y pulsa el boton grande.")
        } catch (e: Exception) {
            log("Abre manual: Ajustes > Apps > Androc > Permisos.")
        }
    }

    /** Permiso externo con UNA linea corta (solo si el automatico dice "sin permiso"). */
    /** Pide a Android no matar a Termux (reemplazo sin root de Estabilizar). */
    /** Interruptor PROPIO de permisos automaticos. Se aplica en el servidor
     *  escribiendo la config global de opencode: {"*":"allow"} o sin regla. */
    private fun autoPerm(): Boolean {
        return getSharedPreferences("app", Context.MODE_PRIVATE).getBoolean("auto_perm", true)
    }

    /** Aplica el auto-aceptar en el servidor (config global, en vivo). */
    private fun applyAutoPermissions(allow: Boolean) {
        try {
            val body = JSONObject()
            if (allow) {
                body.put("permission", "allow")
            } else {
                body.put("permission", JSONObject.NULL)
            }
            httpJson("PATCH", "/global/config", body, 20000)
            val msg = T("Permisos auto aplicados: ", "Auto-approve applied: ") +
                if (allow) "allow" else "default"
            runOnUiThread { log(msg) }
        } catch (e: Exception) {
            val msg = T("No se pudo aplicar permisos auto: ",
                "Could not apply auto-approve: ") + e.message
            runOnUiThread { log(msg) }
        }
    }

    /** Cambia el interruptor global: guarda, avisa y reinicia si el servidor corre. */
    private fun setAutoPerm(now: Boolean) {
        getSharedPreferences("app", Context.MODE_PRIVATE).edit()
            .putBoolean("auto_perm", now).apply()
        log(T("Interruptor permisos-auto: ", "Auto-approve switch: ") + if (now) "SÍ" else "NO")
        snack(if (now) T("Permisos automáticos activados", "Auto-approve enabled")
        else T("Permisos automáticos desactivados", "Auto-approve disabled"))
        if (serverOpen) {
            log(T("Reinicio para aplicar el cambio...", "Restarting to apply the change..."))
            restartServer()
        } else {
            log(T("Se aplicará al arrancar el servidor.", "Will apply on server start."))
        }
    }

    private fun stopRuntime(): String {
        LocalServerService.stop(this)
        LocalRuntime.stop()
        return "runtime local detenido"
    }

    /** Reinicia el runtime embebido: detener y volver a arrancar. */
    private fun restartServer() {
        setBusy(true)
        log("Reiniciando servidor...")
        Thread {
            val out = stopRuntime()
            val gone = waitForPortGone(8000)
            runOnUiThread {
                setBusy(false)
                log("\$ reiniciar (fase 1 detener):\n" + out +
                    (if (gone) "\nDetenido, arrancando..." else "\nAviso: puerto seguia abierto, arranco igual..."))
                startServerSequence()
            }
        }.start()
    }

    /** Detiene el runtime embebido. */
    private fun stopServer() {
        setBusy(true)
        log("Deteniendo servidor...")
        Thread {
            val out = stopRuntime()
            val open = !waitForPortGone(6000)
            runOnUiThread {
                setBusy(false)
                serverOpen = open
                refreshActionButtons()
                setDot(open)
                txtStatus.setText(if (open) T("Servidor abierto (sigue vivo)", "Server open (still alive)")
                else T("Servidor detenido", "Server stopped"))
                log("\$ detener\n" + out + if (open) "\nSIGUE ABIERTO" else "\nOK detenido")
                snack(if (open) T("Sigue abierto, mira el registro", "Still open, check the log")
                else T("Servidor detenido", "Server stopped"))
                if (!open && !chatOnly()) setFullscreen(false)
                if (!open) {
                    getSharedPreferences("app", Context.MODE_PRIVATE).edit()
                        .putBoolean(ServerWatch.PREF_WD_HOLD, true).apply()
                    log(T("Vigía en pausa hasta el próximo arranque.",
                        "Watchdog paused until next start."))
                }
            }
        }.start()
    }

    /** OpenCode 运行时随 APK 内置；需要更新时请安装新版本 App。 */
    private fun startRuntimeUpdate() {
        snack(T("OpenCode va integrado en esta app; actualiza la app para obtener la nueva versión.",
            "OpenCode is included in this app; update the app to get the new version."))
    }

    /** Descarga e instala la nueva version del launcher. */
    private fun installAppUpdateNow() {
        if (!appUpdatePending || appUpdUrl.isEmpty()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
            && !packageManager.canRequestPackageInstalls()) {
            log("Permite 'instalar apps desconocidas' para esta app y vuelve a pulsar Descargar.")
            snack(T("Permite instalar apps y repite", "Allow installing apps and retry"))
            openUnknownSourcesSettings()
            return
        }
        // Si ya se descargo antes (aunque se cancelara el instalador), no se
        // vuelve a bajar: se abre el instalador directamente.
        val apk = appUpdateFile(appUpdTag)
        if (isValidUpdateApk(apk)) {
            getSharedPreferences("app", Context.MODE_PRIVATE).edit()
                .putString("app_apk", apk!!.name).apply()
            installAppUpdate()
            return
        }
        downloadAppUpdate(appUpdUrl, appUpdTag)
    }

    private fun appUpdateFile(tag: String): File? {
        val dir = getExternalFilesDir("updates")
        return if (dir == null) null else File(dir, "launcher-" + tag + ".apk")
    }

    private fun isValidUpdateApk(apk: File?): Boolean {
        if (apk == null || !apk.isFile || apk.length() < 1024 * 1024) return false
        return try {
            val info = packageManager
                .getPackageArchiveInfo(apk.absolutePath, 0)
            info != null && packageName == info.packageName
        } catch (e: Exception) {
            false
        }
    }

    private fun startLocalServer() {
        Thread {
            val t = StringBuilder()
            try {
                t.append("0) runtime local (proot)...\n")
                LocalServerService.start(this)
                t.append("Servicio lanzado; esperando el puerto ").append(PORT).append("...\n")
                val open = waitForPort(20000)
                var httpOk = false
                if (open) {
                    t.append("Puerto abierto; esperando el primer HTTP 200...\n")
                    httpOk = waitForHttp(45000)
                    if (httpOk) applyAutoPermissions(autoPerm())
                }
                val done = open
                val httpOkF = httpOk
                val transcript = t.toString()
                runOnUiThread {
                    setBusy(false)
                    starting = false
                    serverOpen = done
                    refreshActionButtons()
                    setDot(done)
                    txtStatus.setText(if (done) T("Servidor abierto", "Server open")
                    else T("Servidor sigue cerrado", "Server still closed"))
                    log(transcript + if (done)
                        "OK: runtime local en " + URL
                    else "FALLO: revisa logcat con etiqueta OpenCodeLocal")
                    if (done) {
                        getSharedPreferences("app", Context.MODE_PRIVATE).edit()
                            .putBoolean("onboarding_done", true)
                            .putBoolean("wizard_done", true)
                            .putBoolean("setup_ok", true).apply()
                    } else {
                        // Si no arranco, el splash muestra Reintentar y la
                        // app reintenta sola; el panel ya no existe en Next.
                        startupFailed(T("No arranco. Reintentando...",
                            "Did not start. Retrying..."))
                    }
                    snack(if (done) T("Servidor abierto", "Server open")
                    else T("No arranco: mira el registro", "Did not start: check the log"))
                    if (done && !shareBlocksAutoOpen()) {
                        if (httpOkF) {
                            setSplashStatus(T("Abriendo el chat...", "Opening the chat..."))
                            enterChatLocked {
                                loadChatUrl()
                                setFullscreen(true)
                            }
                        } else {
                            // Puerto abierto pero HTTP lento: se sigue esperando
                            // dentro del splash, sin pedirle nada al usuario.
                            setSplashStatus(T("Abriendo el chat...", "Opening the chat..."))
                            Handler(Looper.getMainLooper())
                                .postDelayed({ enterChatBlocking() }, 1500)
                        }
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    setBusy(false)
                    starting = false
                    refreshActionButtons()
                    setDot(false)
                    txtStatus.setText(T("Runtime local fallo", "Local runtime failed"))
                    log(t.toString() + "ERROR: " + e + "\nRevisa logcat con etiqueta OpenCodeLocal.")
                    snack(T("Runtime local fallo, mira el registro", "Local runtime failed, check the log"))
                    startupFailed(T("Runtime local fallo. Reintentando...",
                        "Local runtime failed. Retrying..."))
                }
            }
        }.start()
    }

    /** Arranque SIN root: reparar config + serve, todo por intents RUN_COMMAND
     *  (se ejecutan dentro de Termux; exige allow-external-apps). */
    /** Secuencia: script -> FGS root -> startservice root -> directo -> demonio -> diagnostico. */
    private fun startServerSequence() {
        openGen++
        clearWatchHold()
        setBusy(true)
        if (!LocalRuntime.available(this)) {
            setBusy(false)
            snack(T("Runtime local no disponible", "Local runtime not available"))
            return
        }
        // El runtime local necesita leer/escribir archivos del movil: sin el
        // permiso de archivos se pide ahora y el arranque sigue al volver.
        if (!hasAllFilesAccess()) {
            pendingStartAfterPerms = true
            if (filesPermTried) {
                // Ya se pidio en esta sesion: se avisa y se reintenta solo.
                pendingStartAfterPerms = false
                starting = false
                startupFailed(T("Falta 'todos los archivos' para arrancar el agente",
                    "All files access is needed to start the agent"))
            } else {
                askAllFilesAccess()
            }
            return
        }
        startLocalServer()
    }

    private fun parseShareIntent(intent: Intent?): PendingShare? {
        if (intent == null) return null
        val action = intent.action
        if (Intent.ACTION_SEND != action && Intent.ACTION_SEND_MULTIPLE != action) return null
        val share = PendingShare()
        val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)
        if (text != null) share.text = text.toString()
        val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT)
        if (subject != null) share.subject = subject
        if (Intent.ACTION_SEND_MULTIPLE == action) {
            val streams = intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)
            if (streams != null) {
                for (uri in streams) addShareUri(share, uri)
            }
        } else {
            val stream: Parcelable? = intent.getParcelableExtra(Intent.EXTRA_STREAM)
            if (stream is Uri) addShareUri(share, stream)
        }
        val clip = intent.clipData
        if (clip != null) {
            for (i in 0 until clip.itemCount) addShareUri(share, clip.getItemAt(i).uri)
        }
        clearShareIntent(intent)
        if ((share.text == null || share.text!!.trim().isEmpty()) && share.uris.isEmpty()) return null
        return share
    }

    private fun clearShareIntent(intent: Intent) {
        intent.removeExtra(Intent.EXTRA_TEXT)
        intent.removeExtra(Intent.EXTRA_STREAM)
        intent.clipData = null
    }

    private fun addShareUri(share: PendingShare, uri: Uri?) {
        if (uri == null || share.uris.size >= MAX_SHARE_FILES) return
        val key = uri.toString()
        for (existing in share.uris) {
            if (existing.toString() == key) return
        }
        share.uris.add(uri)
    }

    private fun showShareDialog() {
        val share = pendingShare ?: return
        hideSplash()
        if (shareDialog?.isShowing == true) shareDialog?.dismiss()
        shareFlowActive = true
        shareTargetSessionId = null
        shareTargetSessionTitle = null
        shareSessions.clear()
        shareSessionsLoading = true
        shareSessionsGeneration++
        val generation = shareSessionsGeneration

        val content = layoutInflater.inflate(R.layout.share_sheet, null)
        content.findViewById<TextView>(R.id.shareTitle)
            .setText(T("Compartir con opencode", "Share with opencode"))
        content.findViewById<TextView>(R.id.shareSubtitle)
            .setText(T("Elige dónde enviarlo", "Choose where to send it"))
        content.findViewById<TextView>(R.id.shareSessionLabel)
            .setText(T("Enviar a", "Send to"))
        content.findViewById<TextView>(R.id.sharePreview)
            .setText(sharePreview(share))
        val nameView = content.findViewById<TextView>(R.id.shareSessionName)
        shareSessionNameView = nameView
        val subView = content.findViewById<TextView>(R.id.shareSessionSub)
        shareSessionSubView = subView
        nameView.setText(T("Cargando sesiones…", "Loading sessions…"))
        subView.setText(T("Comprobando servidor", "Checking server"))
        val instructionView = content.findViewById<EditText>(R.id.shareInstruction)
        shareInstructionView = instructionView
        instructionView.setHint(T("Instrucción opcional", "Optional instruction"))
        val send = content.findViewById<MaterialButton>(R.id.shareSend)
        shareSendButton = send
        send.setText(T("Enviar", "Send"))
        content.findViewById<MaterialButton>(R.id.shareCancel)
            .setText(T("Cancelar", "Cancel"))
        content.findViewById<TextView>(R.id.shareFootnote)
            .setText(shareLocationLabel())

        content.findViewById<View>(R.id.shareSessionRow)
            .setOnClickListener { showShareSessionPicker() }
        send.setOnClickListener {
            val instruction = instructionView.text.toString()
            val target = shareTargetSessionId
            pendingShare = null
            shareFlowActive = false
            val dialog = shareDialog
            if (dialog != null) dialog.dismiss()
            startShareSend(share, instruction, target)
        }
        content.findViewById<MaterialButton>(R.id.shareCancel).setOnClickListener {
            pendingShare = null
            shareFlowActive = false
            if (shareDialog != null) shareDialog?.dismiss()
        }

        val dialog = BottomSheetDialog(this)
        shareDialog = dialog
        dialog.setContentView(content)
        styleShareSheet(dialog)
        dialog.setOnDismissListener { d ->
            if (shareDialog != dialog) return@setOnDismissListener
            shareSessionsGeneration++
            shareFlowActive = false
            pendingShare = null
            shareDialog = null
        }
        dialog.show()
        loadShareSessions(generation)
    }

    private fun styleShareSheet(dialog: BottomSheetDialog) {
        dialog.setOnShowListener { d ->
            val sheet = dialog.findViewById<View>(
                com.google.android.material.R.id.design_bottom_sheet) ?: return@setOnShowListener
            sheet.setBackgroundColor(Color.TRANSPARENT)
            val lp = sheet.layoutParams
            lp.height = ViewGroup.LayoutParams.WRAP_CONTENT
            sheet.layoutParams = lp
        }
    }

    private fun showShareSessionPicker() {
        if (shareDialog?.isShowing != true) return
        if (shareSessionPicker?.isShowing == true) return
        val content = layoutInflater.inflate(R.layout.share_session_picker, null)
        content.findViewById<TextView>(R.id.sharePickerTitle)
            .setText(T("Enviar a", "Send to"))
        content.findViewById<TextView>(R.id.sharePickerSub)
            .setText(T("Elige una conversación nueva o existente",
                "Choose a new or existing conversation"))
        val list = content.findViewById<LinearLayout>(R.id.sharePickerList)
        addShareSessionOption(list, null,
            T("Nueva sesión", "New session"),
            T("Crear una conversación nueva", "Create a new conversation"))
        if (shareSessionsLoading) {
            addShareSessionInfo(list, T("Cargando sesiones…", "Loading sessions…"))
        } else if (shareSessions.isEmpty()) {
            addShareSessionInfo(list, T("No hay sesiones todavía", "No sessions yet"))
        } else {
            for (session in shareSessions) {
                val title = if (session.title.trim().isEmpty())
                    T("Sesión sin título", "Untitled session") else session.title.trim()
                addShareSessionOption(list, session.id, title,
                    T("Sesión existente", "Existing session") +
                        (if (session.updated > 0)
                        " · " + shareRelativeTime(session.updated) else ""))
            }
        }
        val cancel = content.findViewById<MaterialButton>(R.id.sharePickerCancel)
        cancel.setText(T("Cancelar", "Cancel"))
        val picker = BottomSheetDialog(this)
        picker.setContentView(content)
        styleShareSheet(picker)
        picker.setOnDismissListener { d ->
            if (shareSessionPicker == picker) shareSessionPicker = null
        }
        cancel.setOnClickListener { picker.dismiss() }
        shareSessionPicker = picker
        picker.show()
    }

    private fun addShareSessionInfo(list: LinearLayout, text: String) {
        val info = TextView(this)
        info.setText(text)
        info.setTextSize(13f)
        info.setTextColor(MaterialColors.getColor(this,
            com.google.android.material.R.attr.colorOnSurfaceVariant, 0xFF9E9E9E.toInt()))
        info.setPadding(dp(4), dp(12), dp(4), dp(12))
        list.addView(info, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    private fun addShareSessionOption(list: LinearLayout, id: String?, title: String,
                                      subtitle: String) {
        val selected = if (id == null)
            shareTargetSessionId == null
        else
            id == shareTargetSessionId
        val surface = MaterialColors.getColor(this,
            com.google.android.material.R.attr.colorSurfaceVariant, 0xFF1B1820.toInt())
        val outline = MaterialColors.getColor(this,
            com.google.android.material.R.attr.colorOutlineVariant, 0xFF49454F.toInt())
        val primary = MaterialColors.getColor(this,
            androidx.appcompat.R.attr.colorPrimary, 0xFFD0BCFF.toInt())
        val onSurface = MaterialColors.getColor(this,
            com.google.android.material.R.attr.colorOnSurface, 0xFFE6E1E5.toInt())
        val onSurfaceVariant = MaterialColors.getColor(this,
            com.google.android.material.R.attr.colorOnSurfaceVariant, 0xFFCAC4D0.toInt())

        val card = MaterialCardView(this)
        card.setCardBackgroundColor(surface)
        card.radius = dp(16).toFloat()
        card.cardElevation = 0f
        card.strokeColor = if (selected) primary else outline
        card.strokeWidth = dp(if (selected) 2 else 1)
        card.isClickable = true
        card.isFocusable = true

        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(dp(12), dp(10), dp(12), dp(10))

        val icon = ImageView(this)
        icon.setBackgroundResource(R.drawable.bg_share_icon)
        icon.setImageResource(if (id == null) R.drawable.ic_add else R.drawable.ic_chat)
        icon.setColorFilter(primary)
        icon.setPadding(dp(7), dp(7), dp(7), dp(7))
        row.addView(icon, LinearLayout.LayoutParams(dp(32), dp(32)))

        val texts = LinearLayout(this)
        texts.orientation = LinearLayout.VERTICAL
        texts.setPadding(dp(10), 0, dp(8), 0)
        val name = TextView(this)
        name.setText(title)
        name.setTextSize(14.5f)
        name.setTextColor(onSurface)
        name.maxLines = 1
        name.ellipsize = android.text.TextUtils.TruncateAt.END
        texts.addView(name)
        val sub = TextView(this)
        sub.setText(subtitle)
        sub.setTextSize(12f)
        sub.setTextColor(onSurfaceVariant)
        sub.maxLines = 1
        sub.ellipsize = android.text.TextUtils.TruncateAt.END
        texts.addView(sub)
        row.addView(texts, LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        val check = ImageView(this)
        check.setImageResource(R.drawable.ic_check)
        check.setColorFilter(primary)
        check.visibility = if (selected) View.VISIBLE else View.INVISIBLE
        row.addView(check, LinearLayout.LayoutParams(dp(22), dp(22)))

        card.addView(row)
        card.setOnClickListener {
            shareTargetSessionId = id
            shareTargetSessionTitle = if (id == null) null else title
            updateShareSessionRow()
            if (shareSessionPicker != null) shareSessionPicker?.dismiss()
        }
        val lp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.bottomMargin = dp(8)
        list.addView(card, lp)
    }

    private fun updateShareSessionRow() {
        val nameView = shareSessionNameView ?: return
        val subView = shareSessionSubView ?: return
        if (shareTargetSessionId == null) {
            nameView.setText(T("Nueva sesión", "New session"))
            subView.setText(T("Se creará al enviar", "Created when you send"))
        } else {
            nameView.setText(shareTargetSessionTitle
                ?: T("Sesión seleccionada", "Selected session"))
            subView.setText(T("Sesión existente", "Existing session"))
        }
    }

    private fun setShareSessionStatus(name: String, sub: String) {
        runOnUiThread {
            if (shareTargetSessionId != null) return@runOnUiThread
            val nameView = shareSessionNameView ?: return@runOnUiThread
            val subView = shareSessionSubView ?: return@runOnUiThread
            nameView.setText(name)
            subView.setText(sub)
        }
    }

    private fun loadShareSessions(generation: Int) {
        Thread {
            val ready = ensureShareServerReady(90000)
            if (generation != shareSessionsGeneration) return@Thread
            if (!ready) {
                runOnUiThread {
                    if (generation != shareSessionsGeneration) return@runOnUiThread
                    shareSessionsLoading = false
                    if (shareTargetSessionId == null) {
                        shareSessionNameView?.setText(T("Nueva sesión", "New session"))
                        shareSessionSubView?.setText(T("Servidor no disponible: se creará al enviar",
                            "Server unavailable: will be created on send"))
                    }
                }
                return@Thread
            }
            try {
                val sessions = fetchShareSessions()
                runOnUiThread {
                    if (generation != shareSessionsGeneration) return@runOnUiThread
                    shareSessions.clear()
                    shareSessions.addAll(sessions)
                    shareSessionsLoading = false
                    if (shareTargetSessionId == null) {
                        updateShareSessionRow()
                    }
                    if (shareSessionPicker?.isShowing == true) {
                        shareSessionPicker?.dismiss()
                        showShareSessionPicker()
                    }
                }
            } catch (e: Exception) {
                val msg = e.message ?: e.toString()
                runOnUiThread {
                    if (generation != shareSessionsGeneration) return@runOnUiThread
                    shareSessionsLoading = false
                    if (shareTargetSessionId == null) {
                        shareSessionNameView?.setText(T("Nueva sesión", "New session"))
                        shareSessionSubView?.setText(T("No se pudieron cargar las sesiones",
                            "Could not load sessions"))
                    }
                    log(T("Share sesiones: ", "Share sessions: ") + msg)
                }
            }
        }.start()
    }

    private fun shareBlocksAutoOpen(): Boolean {
        return shareOpening || shareFlowActive || shareDialog?.isShowing == true
    }

    private fun ensureShareServerReady(timeoutMs: Long): Boolean {
        if (waitForHttp(1500)) return true
        synchronized(shareServerLock) {
            if (!shareServerStarting) {
                if (!isPortOpen()) {
                    shareServerStarting = true
                    shareServerStartFailed = false
                    runOnUiThread {
                        if (btnStart.isEnabled) {
                            setShareSessionStatus(T("Arrancando servidor…", "Starting server…"),
                                T("Puede tardar unos segundos", "This may take a few seconds"))
                            startServerSequence()
                        }
                    }
                }
            }
        }
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (waitForHttp(1000)) {
                synchronized(shareServerLock) {
                    shareServerStarting = false
                }
                return true
            }
            if (shareServerStartFailed) {
                synchronized(shareServerLock) {
                    shareServerStarting = false
                }
                return false
            }
        }
        synchronized(shareServerLock) {
            shareServerStarting = false
        }
        return false
    }

    private fun fetchShareSessions(): List<ShareSession> {
        val array = JSONArray(httpGetText("/session"))
        val sessions = ArrayList<ShareSession>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            if (obj.has("parentID") && !obj.isNull("parentID")
                && obj.optString("parentID", "").isNotEmpty()) continue
            if (obj.has("parentId") && !obj.isNull("parentId")
                && obj.optString("parentId", "").isNotEmpty()) continue
            val id = obj.optString("id", "")
            if (id.isEmpty()) continue
            var updated = 0L
            val time = obj.optJSONObject("time")
            if (time != null) updated = time.optLong("updated", time.optLong("created", 0))
            sessions.add(ShareSession(id, obj.optString("title", ""), updated))
        }
        sessions.sortWith { a, b ->
            val byTime = b.updated.compareTo(a.updated)
            if (byTime != 0) byTime else a.title.compareTo(b.title, ignoreCase = true)
        }
        return if (sessions.size > 20) ArrayList(sessions.subList(0, 20)) else sessions
    }

    private fun shareRelativeTime(millis: Long): String {
        var diff = System.currentTimeMillis() - millis
        if (diff < 0) diff = 0
        if (diff < 60_000L) return T("ahora", "now")
        if (diff < 3_600_000L) return (diff / 60_000L).toString() + T(" min", " min")
        if (diff < 86_400_000L) return (diff / 3_600_000L).toString() + T(" h", " h")
        if (diff < 604_800_000L) return (diff / 86_400_000L).toString() + T(" d", " d")
        return android.text.format.DateFormat.getDateFormat(this)
            .format(java.util.Date(millis))
    }

    private fun sharePreview(share: PendingShare): String {
        val sb = StringBuilder()
        if (share.subject != null && !share.subject!!.trim().isEmpty()) {
            sb.append(share.subject!!.trim()).append("\n\n")
        }
        if (share.text != null && !share.text!!.trim().isEmpty()) {
            var text = share.text!!.trim()
            if (text.length > 1200) text = text.substring(0, 1200) + "..."
            sb.append(text)
        }
        if (share.uris.isNotEmpty()) {
            if (sb.length > 0) sb.append("\n\n")
            sb.append(T("Archivos: ", "Files: ")).append(share.uris.size)
            var i = 0
            while (i < share.uris.size && i < 3) {
                sb.append("\n- ").append(displayName(share.uris[i]))
                i++
            }
            if (share.uris.size > 3) sb.append("\n- ...")
        }
        return sb.toString()
    }

    private fun startShareSend(share: PendingShare, instruction: String?, targetSessionId: String?) {
        if (share.uris.isNotEmpty() && !hasShareStorage()) {
            pendingStorageShare = share
            pendingStorageInstruction = instruction
            pendingStorageSessionId = targetSessionId
            if (Build.VERSION.SDK_INT >= 30) {
                snack(T("Activa 'Todos los archivos' para compartir archivos",
                    "Enable 'All files' to share files"))
                try {
                    startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:" + packageName)))
                } catch (e: Exception) {
                    log("Abre manual: Ajustes > Apps > Androc > Todos los archivos.")
                }
                return
            }
            if (!storageShareAsked) {
                // Android 8-10: se pide una vez; si lo deniega, el envio
                // continua con la carpeta privada de la app.
                storageShareAsked = true
                storagePermLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                return
            }
        }
        pendingShare = null
        enterChatLocked {
            shareOpening = true
            setBusy(true)
            log(T("Compartido: preparando envio...", "Share: preparing..."))
            Thread {
                try {
                    val files = copyShareFiles(share)
                    if (!ensureShareServerReady(90000)) {
                        throw Exception(T("el servidor no arranco", "the server did not start"))
                    }
                    var sid = targetSessionId
                    if (sid == null || sid.isEmpty()) {
                        sid = createShareSession(share)
                    }
                    val sessionId = sid
                    val sessionUrl = shareSessionUrl(sessionId)
                    val message = buildShareMessage(share, files, instruction)
                    runOnUiThread {
                        setBusy(false)
                        setFullscreen(true)
                        webLoad(sessionUrl)
                    }
                    sendSharePrompt(sessionId, message)
                    runOnUiThread { snack(T("Compartido con opencode", "Shared with opencode")) }
                } catch (e: Exception) {
                    val msg = e.message ?: e.toString()
                    runOnUiThread {
                        setBusy(false)
                        log(T("Share fallo: ", "Share failed: ") + msg)
                        snack(T("No se pudo compartir: ", "Could not share: ") + msg)
                    }
                } finally {
                    Handler(Looper.getMainLooper()).postDelayed({ shareOpening = false }, 8000)
                }
            }.start()
        }
    }

    private fun copyShareFiles(share: PendingShare): List<File> {
        val out = ArrayList<File>()
        if (share.uris.isEmpty()) return out
        val dir = shareDir()
        if (!dir.isDirectory && !dir.mkdirs() && !dir.isDirectory) {
            throw Exception(T("no pude crear la carpeta de archivos", "could not create the files folder"))
        }
        cleanupOldShares(dir)
        var total = 0L
        for (index in share.uris.indices) {
            val uri = share.uris[index]
            val dest = File(dir, sanitizeShareName(displayName(uri), uri, index))
            var copied = 0L
            try {
                contentResolver.openInputStream(uri).use { input ->
                    if (input == null) throw Exception(T("no pude leer el archivo", "could not read the file"))
                    FileOutputStream(dest).use { os ->
                        val buf = ByteArray(8192)
                        while (true) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            copied += n
                            total += n
                            if (copied > MAX_SHARE_BYTES) {
                                throw Exception(T("archivo demasiado grande", "file too large"))
                            }
                            if (total > MAX_SHARE_TOTAL_BYTES) {
                                throw Exception(T("archivos demasiado grandes", "files too large"))
                            }
                            os.write(buf, 0, n)
                        }
                    }
                }
            } catch (e: Exception) {
                if (dest.exists()) dest.delete()
                throw e
            }
            out.add(dest)
        }
        return out
    }

    private fun displayName(uri: Uri?): String {
        if (uri == null) return "shared"
        try {
            contentResolver.query(uri,
                arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null).use { c ->
                if (c != null && c.moveToFirst()) {
                    val name = c.getString(0)
                    if (name != null && !name.trim().isEmpty()) return name
                }
            }
        } catch (ignored: Exception) {
        }
        val last = uri.lastPathSegment
        return if (last == null || last.trim().isEmpty()) "shared" else last
    }

    private fun sanitizeShareName(raw: String?, uri: Uri, index: Int): String {
        var name = if (raw == null) "" else raw.trim()
        if (name.isEmpty()) name = "shared"
        name = name.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val dot = name.lastIndexOf('.')
        var ext = if (dot > 0) name.substring(dot) else ""
        var base = if (dot > 0) name.substring(0, dot) else name
        if (base.isEmpty()) base = "shared"
        if (base.length > 60) base = base.substring(0, 60)
        if (ext.length > 16) ext = ""
        if (ext.isEmpty()) {
            val mime = contentResolver.getType(uri)
            if (mime != null) {
                val guessed = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)
                if (guessed != null) ext = "." + guessed
            }
        }
        return index.toString() + "-" + base + "-" + System.currentTimeMillis() + ext
    }

    private fun cleanupOldShares(dir: File) {
        val files = dir.listFiles() ?: return
        val cutoff = System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000
        for (file in files) {
            if (file.isFile && file.lastModified() < cutoff) file.delete()
        }
    }

    private fun buildShareMessage(share: PendingShare, files: List<File>,
                                  instruction: String?): String {
        val sb = StringBuilder()
        if (share.subject != null && !share.subject!!.trim().isEmpty()) {
            sb.append(share.subject!!.trim()).append("\n\n")
        }
        if (share.text != null && !share.text!!.trim().isEmpty()) {
            sb.append(share.text!!.trim()).append("\n\n")
        }
        if (files.isNotEmpty()) {
            sb.append(T("Archivos compartidos:", "Shared files:")).append("\n")
            for (file in files) sb.append("- ").append(file.absolutePath).append("\n")
            sb.append("\n")
        }
        val extra = if (instruction == null) "" else instruction.trim()
        if (extra.isNotEmpty()) sb.append(extra)
        else sb.append(T("Revisa lo que te comparto.", "Take a look at what I'm sharing."))
        return sb.toString().trim()
    }

    private fun shareTitle(share: PendingShare): String {
        var title = share.subject
        if (title == null || title.trim().isEmpty()) {
            if (share.text != null) {
                title = share.text!!.trim()
                val nl = title.indexOf('\n')
                if (nl >= 0) title = title.substring(0, nl)
            }
        }
        if ((title == null || title.trim().isEmpty()) && share.uris.isNotEmpty()) {
            title = displayName(share.uris[0])
        }
        if (title == null || title.trim().isEmpty()) {
            title = T("Compartido desde Android", "Shared from Android")
        }
        title = title.trim()
        return if (title.length > 80) title.substring(0, 80) else title
    }

    private fun createShareSession(share: PendingShare): String {
        val body = JSONObject()
        body.put("title", shareTitle(share))
        val session = httpJson("POST", "/session", body, 20000)
        val id = session.optString("id", "")
        if (id.isEmpty()) throw Exception(T("respuesta sin sesion", "response without a session"))
        return id
    }

    private fun sendSharePrompt(sessionId: String, text: String) {
        val parts = JSONArray()
        parts.put(JSONObject().put("type", "text").put("text", text))
        val body = JSONObject().put("parts", parts)
        val path = "/session/" + Uri.encode(sessionId)
        try {
            httpJson("POST", path + "/prompt_async", body, 30000)
        } catch (e: Exception) {
            val msg = e.message ?: ""
            if (!msg.contains("404")) throw e
            httpJson("POST", path + "/message", body, 600000)
        }
    }

    private fun httpJson(method: String, path: String, body: JSONObject?,
                         readTimeout: Int): JSONObject {
        var c: HttpURLConnection? = null
        try {
            val conn = java.net.URL(URL + path).openConnection() as HttpURLConnection
            c = conn
            conn.requestMethod = method
            conn.connectTimeout = 15000
            conn.readTimeout = readTimeout
            conn.setRequestProperty("Accept", "application/json")
            conn.setRequestProperty("User-Agent", "androc")
            if (body != null) {
                val data = body.toString().toByteArray(StandardCharsets.UTF_8)
                conn.doOutput = true
                conn.setFixedLengthStreamingMode(data.size)
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                conn.outputStream.use { os ->
                    os.write(data)
                }
            }
            val code = conn.responseCode
            val input = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = readAll(input)
            if (code !in 200..299) throw Exception("HTTP " + code + " " + text)
            return if (text.trim().isEmpty()) JSONObject() else JSONObject(text)
        } finally {
            c?.disconnect()
        }
    }

    private fun httpGetText(path: String): String {
        var c: HttpURLConnection? = null
        try {
            val conn = java.net.URL(URL + path).openConnection() as HttpURLConnection
            c = conn
            conn.requestMethod = "GET"
            conn.connectTimeout = 15000
            conn.readTimeout = 20000
            conn.setRequestProperty("Accept", "application/json")
            conn.setRequestProperty("User-Agent", "androc")
            val code = conn.responseCode
            val input = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = readAll(input)
            if (code !in 200..299) throw Exception("HTTP " + code + " " + text)
            return text
        } finally {
            c?.disconnect()
        }
    }

    private fun readAll(input: InputStream?): String {
        if (input == null) return ""
        val sb = StringBuilder()
        BufferedReader(InputStreamReader(input, StandardCharsets.UTF_8)).use { r ->
            var line: String?
            while (true) {
                line = r.readLine() ?: break
                sb.append(line).append('\n')
            }
        }
        return sb.toString()
    }

    private fun shareSessionUrl(sessionId: String): String {
        val key = Base64.getUrlEncoder().withoutPadding()
            .encodeToString(URL.toByteArray(StandardCharsets.UTF_8))
        return URL + "/server/" + key + "/session/" + Uri.encode(sessionId)
    }

    private class PendingShare {
        var text: String? = null
        var subject: String? = null
        val uris: MutableList<Uri> = ArrayList()
    }

    private class ShareSession(val id: String, val title: String, val updated: Long)

    /** Puente: la web cree que crea Notification; en realidad avisa a Android. */
    private inner class NotifBridge {
        @JavascriptInterface
        fun post(title: String?, body: String?) {
            val t = if (title == null || title.isEmpty()) "opencode" else title
            val b = body ?: ""
            runOnUiThread { notifyAgentDone(t, b) }
        }
    }

    /** Puente para el interruptor de permisos de la web. */
    private inner class ConfigBridge {
        @JavascriptInterface
        fun autoAccept(): String {
            return if (autoPerm()) "1" else "0"
        }

        @JavascriptInterface
        fun toggleAutoAccept() {
            runOnUiThread { setAutoPerm(!autoPerm()) }
        }

        @JavascriptInterface
        fun debug(msg: String?) {
            Log.d("OpenCode", "auto-shim-js: " + msg)
            AppLog.line("web", msg)
        }

        /** HOME real del servidor (ruta larga, sin alias). */
        @JavascriptInterface
        fun homeDir(): String {
            return LocalRuntime.homeDir(this@MainActivity).absolutePath
        }

        /** La SPA ya pinto contenido real: se puede retirar el splash. */
        @JavascriptInterface
        fun uiReady() {
            runOnUiThread { hideSplash() }
        }
    }

    /**
     * onPageFinished llega con el HTML vacio: la SPA tarda varios segundos en
     * hidratar la instancia. Si se retira el splash ahi se ve un negro largo
     * (el "congelado" al abrir sesion). Se espera a que #root tenga contenido.
     */
    private fun watchUiReady() {
        try {
            web.evaluateJavascript(
                "(function(){try{" +
                    "if(window.__ocReadyObs)return 'ya';" +
                    "var root=document.getElementById('root');" +
                    "if(!root)return 'no-root';" +
                    "var done=false;" +
                    "function check(){if(done)return;" +
                    "var n=root.querySelectorAll('*').length;" +
                    "if(n<40)return;" +
                    "var sig=root.querySelector('textarea,[contenteditable=\"true\"],nav,[data-slot]');" +
                    "if(!sig&&n<120)return;" +
                    "done=true;" +
                    "if(window.__ocReadyObs)window.__ocReadyObs.disconnect();" +
                    "try{ocConfig.uiReady();}catch(e){}}" +
                    "window.__ocReadyObs=new MutationObserver(function(){" +
                    "if(window.__ocReadyT)return;" +
                    "window.__ocReadyT=setTimeout(function(){" +
                    "window.__ocReadyT=null;check();},120);});" +
                    "window.__ocReadyObs.observe(root,{childList:true,subtree:true});" +
                    "setTimeout(check,700);" +
                    "return 'ready-watch';}catch(e){return 'ERR:'+e;}})()"
            ) { v -> Log.d("OpenCode", "ui-ready: " + v) }
        } catch (e: Exception) {
            Log.d("OpenCode", "ui-ready fallo: " + e.message)
            hideSplash()
        }
        // Red de seguridad: nunca dejar el splash eterno si la SPA no arranca.
        progressHandler.removeCallbacks(splashFallback)
        progressHandler.postDelayed(splashFallback, 15000)
    }

    private val splashFallback = Runnable { hideSplash() }

    /** Instala el puente en la pagina (la SPA lo conserva; se repone en cada carga). */
    private fun bridgeNotifications() {
        try {
            web.evaluateJavascript(
                "(function(){try{" +
                    "if(window.__ocNotifBridged)return 'ya';" +
                    "window.__ocNotifBridged=true;" +
                    "function N(t,o){o=o||{};" +
                    "try{ocNotify.post(String(t),String(o.body||''));}catch(e){}" +
                    "this.title=String(t);this.body=String(o.body||'');" +
                    "this.onclick=null;this.close=function(){};}" +
                    "N.permission='granted';" +
                    "N.requestPermission=function(){return Promise.resolve('granted');};" +
                    "window.Notification=N;return 'puente-ok';}" +
                    "catch(e){return 'ERR:'+e;}})()"
            ) { v -> Log.d("OpenCode", "notif-bridge: " + v) }
        } catch (e: Exception) {
            Log.d("OpenCode", "notif-bridge fallo: " + e.message)
        }
    }

    private fun ensureAgentChannel() {
        try {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(NotificationChannel(
                "oc-agent", "Agente",
                NotificationManager.IMPORTANCE_DEFAULT))
        } catch (ignored: Exception) {
        }
    }

    /** Aviso de agente: solo si NO estas mirando el chat (si no, ya lo ves). */
    private fun notifyAgentDone(title: String, body: String) {
        try {
            if (appForeground && fullscreen) return
            ensureAgentChannel()
            val open = Intent(this, MainActivity::class.java)
            open.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            val pi = PendingIntent.getActivity(this, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val n = android.app.Notification.Builder(this, "oc-agent")
                .setContentTitle(title)
                .setContentText(body)
                .setSmallIcon(R.drawable.ic_logo)
                .setContentIntent(pi)
                .setAutoCancel(true)
                .build()
            (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
                .notify(agentNotifId++, n)
            Log.d("OpenCode", "notif agente: " + title)
        } catch (e: Exception) {
            Log.d("OpenCode", "notif fallo: " + e.message)
        }
    }

    /**
     * Ajustes/Ayuda van enterrados al fondo de la lista: los MUEVE a una barra
     * fija al final del scroll (siempre visibles) con texto agrandado/avivado.
     * La barra vive dentro del sidebar: si cambia de ruta, muere con el.
     */
    private var footTries = 0

    private fun boostSidebarFooter() {
        try {
            web.evaluateJavascript(
                "(function(){try{" +
                    "var old=document.getElementById('oc-footbar');" +
                    "var labels=['Ajustes','Settings','Ayuda','Help'];" +
                    // Recorrer nodos de texto evita el textContent de cada
                    // elemento (coste O(n^2) en paginas con muchos mensajes).
                    "function scan(){var out=[],w=document.createTreeWalker(" +
                    "document.body,NodeFilter.SHOW_TEXT,null),n;" +
                    "while((n=w.nextNode())&&out.length<12){" +
                    "var t=(n.nodeValue||'').trim();" +
                    "if(labels.indexOf(t)<0)continue;" +
                    "var e=n.parentElement;if(!e)continue;" +
                    "if(e.closest&&e.closest('#oc-footbar'))continue;" +
                    "var r=(e.closest('button')||e.closest('a')||e.closest('[role=\"button\"]')||e);" +
                    "var seen=false;" +
                    "for(var q=0;q<out.length;q++)if(out[q][1]===r){seen=true;break;}" +
                    "if(!seen)out.push([t,r]);}" +
                    "return out;}" +
                    "function hide(list){for(var i=0;i<list.length;i++)" +
                    "list[i][1].style.setProperty('display','none','important');}" +
                    "if(old){hide(scan());return 'done';}" +
                    "var all=scan();" +
                    "if(!all.length)return 'none';" +
                    // La SPA pinta dos copias de Settings/Help: a la barra va
                    // solo la primera de cada etiqueta y el resto se oculta.
                    "var list=[],dups=[];" +
                    "for(var i=0;i<all.length;i++){var lab=all[i][0],seen=false;" +
                    "for(var j=0;j<list.length;j++)if(list[j][0]===lab){seen=true;break;}" +
                    "if(seen)dups.push(all[i]);else list.push(all[i]);}" +
                    "var sc=list[0][1];while(sc&&sc!==document.body){" +
                    "if(sc.scrollHeight>sc.clientHeight+50)break;sc=sc.parentElement;}" +
                    "if(!sc||sc===document.body)return 'noscroll';" +
                    // El viewport del scroll es transparente; el color real
                    // esta en un ancestro. Sin fondo la barra se solapa con
                    // las ultimas sesiones y se leen las dos capas.
                    "function solid(c){if(!c||c==='transparent')return false;" +
                    "var m=/^rgba?\\(([^)]+)\\)\$/.exec(c);if(!m)return false;" +
                    "var p=m[1].split(',');" +
                    "return p.length<4||parseFloat(p[3])>=0.95;}" +
                    "var bg='rgb(22,22,22)',bx=sc,panel=sc.parentElement||sc;" +
                    "while(bx&&bx!==document.body){var b=getComputedStyle(bx).backgroundColor;" +
                    "if(solid(b)){bg=b;panel=bx;break;}" +
                    "bx=bx.parentElement;}" +
                    // La lista de sesiones es virtualizada y monta despues: si
                    // la barra va dentro del scroll acaba entre las filas. Se
                    // ancla al panel del sidebar, fuera del area que scrollea.
                    "var bar=document.createElement('div');bar.id='oc-footbar';" +
                    "bar.style.cssText='position:absolute;left:0;right:0;bottom:0;z-index:5;" +
                    "display:flex;gap:8px;padding:10px 12px;background:'+bg+';';" +
                    "for(var i=0;i<list.length;i++){var r=list[i][1];" +
                    "r.style.removeProperty('display');" +
                    "r.style.setProperty('flex','1','important');" +
                    "r.style.setProperty('justify-content','center','important');" +
                    "r.style.setProperty('color','#ffffff','important');" +
                    "var xs=r.querySelectorAll('*');" +
                    "for(var j=0;j<xs.length;j++){var t=(xs[j].textContent||'').trim();" +
                    "if(labels.indexOf(t)>=0){xs[j].style.setProperty('font-size','17px','important');" +
                    "xs[j].style.setProperty('font-weight','600','important');" +
                    "xs[j].style.setProperty('color','#ffffff','important');}}" +
                    "bar.appendChild(r);}" +
                    "if(getComputedStyle(panel).position==='static')" +
                    "panel.style.setProperty('position','relative','important');" +
                    "panel.appendChild(bar);" +
                    "try{var bh=bar.offsetHeight||64;" +
                    "sc.style.setProperty('padding-bottom',(bh+8)+'px','important');}" +
                    "catch(e2){}" +
                    "hide(dups);" +
                    "return list.length+'barok';" +
                    "}catch(err){return 'FERR';}})()"
            ) { v ->
                Log.d("OpenCode", "foot-fix: " + v)
                // La lista hidrata tarde: reintentar acotado si aun no existe.
                if (v != null && (v.contains("none") || v.contains("FERR")) && footTries < 3) {
                    footTries++
                    progressHandler.postDelayed({ boostSidebarFooter() }, 1200)
                } else if (v != null && (v.contains("ok") || v.contains("done"))) {
                    footTries = 0
                }
            }
        } catch (e: Exception) {
            Log.d("OpenCode", "foot-fix fallo: " + e.message)
        }
    }

    /** La barra muere con el sidebar en cada navegacion SPA: una sola pasada
     *  acotada y con retardo, en vez de encadenar inyecciones completas. */
    private val footbarTask = Runnable { boostSidebarFooter() }

    private fun scheduleFootbar() {
        progressHandler.removeCallbacks(footbarTask)
        progressHandler.postDelayed(footbarTask, 220)
    }

    private fun basicAuth(): String {
        val raw = "opencode:" + LocalRuntime.serverPassword(this)
        return "Basic " + Base64.getEncoder().encodeToString(
            raw.toByteArray(StandardCharsets.UTF_8))
    }

    /** JavaScript de assets/ que se sirve antes del paquete de la SPA. */
    private fun assetScript(name: String): String {
        val cached = scriptCache[name]
        if (cached != null) return cached
        var body = ""
        try {
            assets.open(name).use { input ->
                body = readAll(input)
            }
        } catch (e: Exception) {
            log(name + " no disponible: " + e)
        }
        scriptCache[name] = body
        return body
    }

    private class IndexDoc(val html: String, val csp: String?)

    /** Descarga el HTML del servidor local con la misma auth que el WebView. */
    private fun fetchIndexDoc(pathAndQuery: String?): IndexDoc? {
        var c: HttpURLConnection? = null
        try {
            var pq = pathAndQuery
            if (pq == null || pq.isEmpty()) pq = "/"
            val conn = java.net.URL(URL + pq).openConnection() as HttpURLConnection
            c = conn
            conn.requestMethod = "GET"
            conn.connectTimeout = 2500
            conn.readTimeout = 4000
            conn.useCaches = false
            conn.setRequestProperty("Authorization", basicAuth())
            // v2 also requires the pairing session cookie. The WebView has
            // it after /auth/connect; a separate HttpURLConnection does not.
            try {
                val cookie = CookieManager.getInstance().getCookie(URL)
                if (cookie != null && cookie.isNotEmpty()) {
                    conn.setRequestProperty("Cookie", cookie)
                }
            } catch (ignored: Exception) {
            }
            conn.setRequestProperty("Accept", "text/html")
            conn.setRequestProperty("Accept-Encoding", "identity")
            conn.setRequestProperty("User-Agent", "androc")
            if (conn.responseCode != 200) {
                Log.d("OpenCode", "early html status " + conn.responseCode)
                return null
            }
            val type = conn.contentType
            if (type != null && !type.lowercase(Locale.ROOT).contains("text/html")) {
                return null
            }
            return IndexDoc(readAll(conn.inputStream),
                conn.getHeaderField("Content-Security-Policy"))
        } catch (e: Exception) {
            log("early html: " + e)
            return null
        } finally {
            c?.disconnect()
        }
    }

    /**
     * /oc-early.js tiene que correr ANTES del paquete de la SPA: ademas de la
     * cache de /provider, completa las APIs nuevas que un WebView viejo no
     * trae (URL.canParse, Promise.try...). Si el WebView no llamo al
     * interceptor para el 302 de /auth/connect, el script solo se pudo
     * inyectar tarde y la SPA ya murio al arrancar con
     * "TypeError: URL.canParse is not a function". En ese caso se recarga una
     * vez con la misma cabecera Basic: la siguiente carga si pasa por el
     * interceptor, el script queda en <head> y la SPA arranca con los shims.
     */
    private fun checkEarlyScript(view: WebView, url: String) {
        val probe = "(function(){" +
            "var early=!!window.__ocEarlyV1;" +
            "var modern=typeof URL.canParse==='function'" +
            "&&typeof Promise.try==='function'" +
            "&&typeof Map.groupBy==='function'" +
            "&&typeof Array.prototype.toSorted==='function';" +
            "return early+','+modern;})()"
        view.evaluateJavascript(probe) { value ->
            var state = value ?: ""
            state = state.replace("\"", "")
            if (state.startsWith("true")) return@evaluateJavascript
            Log.d("OpenCode", "early missing; injecting late")
            // core-js primero: oc-early.js ya solo anade AbortSignal.
            view.evaluateJavascript(assetScript("oc-corejs.js"), null)
            view.evaluateJavascript(assetScript("oc-early.js"), null)
            // Si el motor ya tiene las APIs solo faltaba la cache de fetch.
            if (state.endsWith("true") || earlyReloadTried) return@evaluateJavascript
            earlyReloadTried = true
            Log.d("OpenCode", "webview antiguo sin los shims; recargando una vez")
            webLoad(url)
        }
    }

    /**
     * Mete los scripts previos en <head>: core-js (APIs que un WebView viejo
     * no trae) y el launcher (cache de /provider, rutas del selector). Los
     * dos son classicos, asi que corren antes del paquete type="module".
     */
    private fun injectEarlyScript(html: String): String {
        val head = html.indexOf("<head>")
        val tag = "<script src=\"/oc-corejs.js\"></script>" +
            "<script src=\"/oc-early.js\"></script>"
        if (head >= 0) {
            val at = head + "<head>".length
            return html.substring(0, at) + tag + html.substring(at)
        }
        return tag + html
    }

    /** Carga con Basic auth para el servidor local (la UI v2 la exige). */
    private fun webLoad(url: String) {
        val headers = HashMap<String, String>()
        headers["Authorization"] = basicAuth()
        web.loadUrl(url, headers)
    }

    /** Una sola carga de la URL (evita recargas dobles que se ven como saltos).
     *  v2 exige una cookie de sesion: se obtiene un link /auth/connect/<code>
     *  y se carga ese, en vez de la raiz (que mostraria la pantalla de login). */
    @Volatile
    private var v2PairingUrl: String? = null

    /** true: ya se mostro el frontend Compose embebido (no se vuelve a montar). */
    private var mobileUiShown = false

    @Synchronized
    private fun loadChatUrl() {
        // Un solo APK: frontend Compose embebido (:ui), sin WebView ni app aparte.
        if ("mobile" == BuildConfig.UI_MODE && !mobileUiShown) {
            mobileUiShown = true
            showMobileUi()
            return
        }
        if (!urlLoading && web.url == null) {
            urlLoading = true
            val cached = v2PairingUrl
            if (cached != null) {
                webLoad(cached)
                return
            }
            Thread({
                val pair = LocalRuntime.pairingUrl(this)
                v2PairingUrl = pair
                runOnUiThread {
                    if (!isFinishing) webLoad(pair ?: URL)
                }
            }, "v2-pair").start()
        }
    }

    private fun showMobileUi() {
        val pwd = LocalRuntime.serverPassword(this)
        runOnUiThread {
            // setFullscreen toca las vistas del layout viejo; se hace antes de
            // reemplazar el content view por Compose.
            try {
                setFullscreen(true)
            } catch (ignored: Throwable) {
            }
            try {
                // adjustResize: el sistema encoge la ventana y el input sube con
                // el teclado. La UI Compose ya respeta los insets que recibe.
                OpenCodeMobileHost.setServerModelWriter(
                    AppServerModelWriter(this))
                OpenCodeMobileHost.show(this, URL, pwd, null, null,
                    true, true)
            } catch (t: Throwable) {
                Log.w("OpenCodeLocal", "frontend Compose fallo; se usa el WebView: " + t, t)
                mobileUiShown = false
                urlLoading = false
                loadChatUrl()
            }
        }
    }

    /** Generacion de la peticion de entrar: una nueva anula la espera anterior. */
    private var openGen = 0

    /** Dialogos que se reabren al refrescar: se cierran antes para no apilarse
     *  (al Cerrar salian los viejos con los borrados). */
    private var usageDlg: AlertDialog? = null
    private var logDlg: AlertDialog? = null

    /** Chat-first: al abrir la app, si el servidor ya responde, directo al chat sin toques.
     *  Si esta caido, lo arranca solo y la secuencia abre el chat al acabar. */
    /** Next: el panel no existe; solo el chat (o el splash mientras arranca). */
    private fun applyChatOnlyChrome() {
        fullscreen = true
        findViewById<View>(R.id.appBar).visibility = View.GONE
        findViewById<View>(R.id.progress).visibility = View.GONE
        findViewById<View>(R.id.cardStatus).visibility = View.GONE
        btnStart.visibility = View.GONE
        btnOpen.visibility = View.GONE
        findViewById<View>(R.id.boxAdvanced).visibility = View.GONE
        val logCard = findViewById<View>(R.id.cardLog)
        logCard?.visibility = View.GONE
        cardWeb.visibility = View.VISIBLE
        // onCreate deja boxContent transparente para la entrada del splash; en
        // Next no hay animacion de panel, asi que se muestra ya.
        boxContent.alpha = 1f
        boxContent.translationY = 0f
        applyChatChrome(true)
        fabControls.visibility = View.GONE
    }

    /** El arranque fallo: se queda el splash con un reintento (nunca el panel). */
    private fun startupFailed(message: String) {
        starting = false
        setBusy(false)
        if (!chatOnly()) {
            hideSplash()
            return
        }
        setSplashStatus(message)
        if (!splashDone && splashRetry != null) {
            splashRetry?.visibility = View.VISIBLE
        } else if (retryAttempt == 0) {
            snack(message)
        }
        scheduleStartupRetry()
    }

    private fun scheduleStartupRetry() {
        if (!chatOnly() || pendingRetry != null || isFinishing) return
        val delays = intArrayOf(3000, 5000, 10000, 20000, 30000)
        val idx = Math.min(retryAttempt, delays.size - 1)
        retryAttempt++
        val retry = Runnable {
            pendingRetry = null
            if (isFinishing || serverOpen || starting) return@Runnable
            if (!hasAllFilesAccess()) {
                startupFailed(T("Falta 'todos los archivos' para arrancar el agente",
                    "All files access is needed to start the agent"))
                return@Runnable
            }
            splashRetry?.visibility = View.GONE
            setSplashStatus(T("Reintentando...", "Retrying..."))
            startServerSequence()
        }
        pendingRetry = retry
        Handler(Looper.getMainLooper()).postDelayed(retry, delays[idx].toLong())
    }

    private fun retryStartupNow() {
        val retry = pendingRetry
        if (retry != null) {
            Handler(Looper.getMainLooper()).removeCallbacks(retry)
            pendingRetry = null
        }
        retryAttempt = 0
        splashRetry?.visibility = View.GONE
        setSplashStatus(T("Reintentando...", "Retrying..."))
        startServerSequence()
    }

    private fun autoOpenIfRunning() {
        if (LocalRuntime.available(this)) {
            // Runtime local: arranca solo y no se repite si ya esta arrancando.
            if (serverOpen || starting) return
            starting = true
            Handler(Looper.getMainLooper()).post {
                setSplashStatus(T("Arrancando servidor...", "Starting server..."))
                startServerSequence()
            }
            return
        }
        setSplashStatus(T("Comprobando servidor...", "Checking server..."))
        Thread {
            if (waitForHttp(15000)) {
                runOnUiThread {
                    setSplashStatus(T("Abriendo el chat...", "Opening the chat..."))
                    // Si responde, el setup esta probado: asistente completado.
                    enterChatLocked {
                        loadChatUrl()
                        setFullscreen(true)
                    }
                }
            } else if (!isPortOpen()) {
                runOnUiThread {
                    setSplashStatus(T("Arrancando servidor...", "Starting server..."))
                    if (btnStart.isEnabled) btnStart.performClick()
                }
            } else {
                setSplashStatus(T("Preparando controles...", "Preparing controls..."))
            }
        }.start()
    }

    /** Interruptor de bloqueo (Opciones, apagado por defecto). */
    private fun lockOn(): Boolean {
        return getSharedPreferences("app", Context.MODE_PRIVATE)
            .getBoolean("app_lock", false)
    }

    /** Puerta del chat: con bloqueo activo pide el desbloqueo del movil una vez;
     *  sin bloqueo (o ya pasado) sigue directo. */
    private fun enterChatLocked(after: Runnable) {
        if (!lockOn() || unlockedRun) {
            after.run()
            return
        }
        val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (km == null || !km.isDeviceSecure) {
            snack(T("Pon bloqueo al móvil primero (Ajustes > Seguridad)",
                "Set a screen lock first (Settings > Security)"))
            try {
                startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))
            } catch (e: Exception) {
                log("Abre manual: Ajustes > Seguridad > Bloqueo de pantalla.")
            }
            return
        }
        try {
            val auth = km.createConfirmDeviceCredentialIntent(
                T("Desbloquea para entrar al chat", "Unlock to open the chat"), "")
            if (auth == null) {
                after.run()
                return
            }
            pendingUnlock = after
            lockLauncher.launch(auth)
        } catch (e: Exception) {
            log("Bloqueo no disponible, entro igual: " + e.message)
            after.run()
        }
    }

    /** Entrar al chat esperando respuesta real (nunca pantalla en blanco):
     *  si esta caido lo arranca solo; espera HTTP hasta 60s con cuenta atras;
     *  sin respuesta deja panel + reintento. */
    private fun enterChatBlocking() {
        enterChatLocked(Runnable { enterChatBlockingCore() })
    }

    private fun enterChatBlockingCore() {
        val gen = ++openGen
        setBusy(true)
        txtStatus.setText(T("Comprobando servidor…", "Checking server…"))
        Thread {
            if (!isPortOpen()) {
                runOnUiThread {
                    if (gen != openGen) return@runOnUiThread
                    if (!btnStart.isEnabled) {
                        // Boton oscurecido = pasos a medias: no se arranca a
                        // ciegas, la tira de puntos dice que falta.
                        txtStatus.setText(T("Faltan pasos: completa los puntos",
                            "Steps missing: complete the dots"))
                        log("Abrir chat: aun faltan pasos del primer arranque." +
                            " Completa la lista de puntos y pulsa Iniciar.")
                        setBusy(false)
                        return@runOnUiThread
                    }
                    txtStatus.setText(T("Servidor parado: arrancando…", "Server stopped: starting…"))
                    log("Abrir chat con servidor parado: arranco solo.")
                    btnStart.performClick()
                    setBusy(false)
                }
                return@Thread // la secuencia de arranque abre el chat sola al acabar
            }
            var waited = 0
            while (waited < 60) {
                if (gen != openGen || isFinishing) return@Thread
                if (waitForHttp(5000)) break
                val s = waited + 5
                runOnUiThread {
                    if (gen == openGen) txtStatus.setText(
                        T("Esperando respuesta… " + s + "s", "Waiting for answer… " + s + "s"))
                }
                waited += 5
            }
            if (gen != openGen || isFinishing) return@Thread
            val ready = waitForHttp(3000)
            if (ready) applyAutoPermissions(autoPerm())
            runOnUiThread {
                setBusy(false)
                if (gen != openGen) return@runOnUiThread
                if (ready) {
                    loadChatUrl()
                    web.onResume()
                    web.resumeTimers()
                    setFullscreen(true)
                } else if (isPortOpen()) {
                    // Puerto abierto pero sin HTTP en 60s: servidor colgado
                    // (escucha pero no responde). Reinicio solo, sin pedir nada.
                    txtStatus.setText(T("Servidor colgado: reiniciando solo…",
                        "Hung server: restarting alone…"))
                    log("Puerto abierto sin HTTP 200 en 60s: servidor colgado," +
                        " reinicio solo (equivale a Reiniciar).")
                    snack(T("Servidor colgado, reiniciando…", "Hung server, restarting…"))
                    restartServer()
                } else {
                    log("Chat sin HTTP 200 en 60s: no abro (evita blanco)." +
                        " Reintento automatico.")
                    startupFailed(T("Sin respuesta del servidor. Reintentando...",
                        "No answer from the server. Retrying..."))
                }
            }
        }.start()
    }

    /** La tarjeta abre el chat si hay servidor (sustituye al boton Abrir UI). */
    private fun openChatIfRunning() {
        enterChatBlocking()
    }

    private fun isOnboarded(): Boolean {
        return getSharedPreferences("app", Context.MODE_PRIVATE)
            .getBoolean("onboarding_done", false)
    }

    /** Idioma: automatico (idioma del movil) salvo override manual ES/EN. */
    private fun useEn(): Boolean {
        val l = getSharedPreferences("app", Context.MODE_PRIVATE).getString("lang", "auto")
        if ("es" == l) return false
        if ("en" == l) return true
        if ("zh" == l) return false
        val dl = Locale.getDefault().language
        return dl == null || (!dl.startsWith("es") && !dl.startsWith("zh"))
    }

    private fun useZh(): Boolean {
        return Zh.isZh(this)
    }

    private fun T(es: String, en: String): String {
        return if (useZh()) Zh.tr(en) else (if (useEn()) en else es)
    }

    private fun toggleLang() {
        val cur = getSharedPreferences("app", Context.MODE_PRIVATE).getString("lang", "auto")
        val next = when (cur) {
            "zh" -> "en"
            "en" -> "es"
            "es" -> "auto"
            else -> "zh"
        }
        getSharedPreferences("app", Context.MODE_PRIVATE).edit().putString("lang", next).apply()
        val l = findViewById<TextView>(R.id.txtLog)
        val ls = l?.text?.toString() ?: ""
        snack(if ("zh" == next) "语言：中文" else if ("en" == next)
            "Language: English" else if ("es" == next)
            "Idioma: español" else "语言：跟随系统")
        applyLang()
        // No restaurar el texto inicial en el idioma viejo; lo demas se conserva.
        val es0 = "Listo. Pulsa Iniciar y abrir."
        val en0 = "Ready. Press Start and open."
        val l2 = findViewById<TextView>(R.id.txtLog)
        if (l2 != null && ls.isNotEmpty() && ls != es0 && ls != en0) l2.setText(ls)
        checkStatus(false)
    }

    /** Repinta todos los textos visibles de la app en el idioma actual. */
    private fun applyLang() {
        val tb = findViewById<MaterialToolbar>(R.id.toolbar)
        val menu = tb?.menu
        if (menu != null) {
            menu.findItem(R.id.action_lang)?.title = "中/EN/ES"
            menu.findItem(R.id.action_controls)?.title = T("Controles", "Controls")
        }
        setLangText(R.id.btnStart, T("Iniciar y abrir", "Start and open"))
        setLangText(R.id.btnOpen, T("Abrir chat", "Open chat"))
        setLangText(R.id.btnRestart, T("Reiniciar", "Restart"))
        setLangText(R.id.btnStop, T("Detener", "Stop"))
        setLangText(R.id.btnCopy, T("Copiar", "Copy"))
        setLangText(R.id.btnClear, T("Limpiar", "Clear"))
        setLangText(R.id.logTitle, T("Registro", "Log"))
        setLangText(R.id.txtLog, T("Listo. Pulsa Iniciar y abrir.", "Ready. Press Start and open."))
        setLangText(R.id.txtStatus, T("Servidor ?", "Server ?"))
        setLangText(R.id.splashRetry, T("Reintentar", "Retry"))
        refreshUpdateBtn()
    }

    private fun setLangText(id: Int, s: String) {
        val v = findViewById<TextView>(id)
        if (v != null) v.setText(s)
    }

    /** Root efectivo del movil. */
    /** Sin root: oculta Estabilizar. El boton de descarga lo maneja la guia. */
    private fun checkStatus(verbose: Boolean) {
        setBusy(true)
        Thread {
            val open = isPortOpen()
            runOnUiThread {
                setBusy(false)
                setDot(open)
                txtStatus.setText(if (open) T("Servidor abierto", "Server open")
                else T("Servidor cerrado", "Server closed"))
                serverOpen = open
                refreshActionButtons()
                if (verbose) {
                    log(if (open) "OK: puerto " + PORT + " abierto"
                    else "Puerto " + PORT + " cerrado. Pulsa Iniciar o usa el boton Termux.")
                    snack(if (open) T("Servidor abierto", "Server open")
                    else T("Servidor cerrado", "Server closed"))
                }
                // Solo calienta la pagina si responde de verdad (si no, el error
                // dejaba blanco y getUrl ya no nulo impedia reintentar).
                // En runtime local NO se precarga: el arranque local abre el
                // chat a pantalla completa y precargarlo dejaba el panel
                // delante de la web (parpadeo de la pantalla inicial).
                if (open && web.url == null && !LocalRuntime.available(this)
                    && waitForHttp(6000)) loadChatUrl()
            }
        }.start()
    }

    /** Aviso de update: compara instalada vs ultima de GitHub (cache 24h).
     *  Con runtime empaquetado solo avisa: el binario va dentro del APK. */
    private fun checkForUpdate(verbose: Boolean) {
        val local = LocalRuntime.available(this)
        val activeVer = LocalRuntime.activeVersion(this)
        val runtimeKey = if (local) "local:" + activeVer else "remote"
        val p = getSharedPreferences("app", Context.MODE_PRIVATE)
        val ts = p.getLong("upd_ts", 0)
        val fresh = p.getInt("upd_v", 0) == 5
            && (p.getString("upd_installed", "") ?: "").isNotEmpty()
            && runtimeKey == p.getString("upd_runtime", "")
            && System.currentTimeMillis() - ts < 24L * 3600 * 1000
        if (fresh && !verbose) {
            updatePending = p.getBoolean("upd_pending", false)
            updateInstallable = !local
            updInstalled = p.getString("upd_installed", "") ?: ""
            updLatest = p.getString("upd_latest", "") ?: ""
            refreshUpdateBtn()
            if (updatePending) snack(if (local)
                bundledUpdateText(updInstalled, updLatest)
            else T("Actualización disponible: ", "Update available: ") +
                updInstalled + " → " + updLatest)
            maybeNotifyOpencode(updatePending, updInstalled, updLatest)
            return
        }
        Thread {
            synchronized(updDbg) {
                updDbg.setLength(0)
                updDbg.append("local=").append(activeVer)
                updDbg.append(" arch=").append(if (hasAllFilesAccess()) "ok" else "sin-acceso")
            }
            Log.d("OC-Update", "check hilo: local=" + local +
                " arch=" + hasAllFilesAccess())
            val installed = if (local) activeVer else queryInstalledVersion()
            val latest = fetchLatestTag()
            val pending = installed != null && latest != null
                && cmpVer(latest, installed) > 0
            getSharedPreferences("app", Context.MODE_PRIVATE).edit()
                .putInt("upd_v", 5)
                .putLong("upd_ts", System.currentTimeMillis())
                .putString("upd_runtime", runtimeKey)
                .putBoolean("upd_pending", pending)
                .putString("upd_installed", installed ?: "")
                .putString("upd_latest", latest ?: "").apply()
            runOnUiThread {
                updatePending = pending
                updateInstallable = !local
                updInstalled = installed ?: ""
                updLatest = latest ?: ""
                refreshUpdateBtn()
                maybeNotifyOpencode(pending, updInstalled, updLatest)
                synchronized(updDbg) {
                    log("Update-check: " + updDbg + " inst=[" + updInstalled +
                        "] latest=[" + updLatest + "] pendiente=" + pending)
                    // Espejo a /sdcard para depurar por adb (mismo patron que update.progress).
                    try {
                        val d = File(Environment.getExternalStorageDirectory(),
                            ".opencode-android")
                        d.mkdirs()
                        FileWriter(File(d, "update-check.log"), false).use { w ->
                            w.write("Update-check: " + updDbg + " inst=[" + updInstalled +
                                "] latest=[" + updLatest + "] pendiente=" + pending + "\n")
                        }
                    } catch (ignored: Exception) {
                    }
                }
                if (verbose) {
                    if (installed == null || latest == null)
                        snack(if (local)
                            T("No se pudo comprobar (sin red)", "Could not check (no network)")
                        else T("No se pudo comprobar (sin red o sin Termux)",
                            "Could not check (no network or no Termux)"))
                    else if (pending)
                        snack(if (local)
                            bundledUpdateText(installed, latest)
                        else T("Actualización disponible: ", "Update available: ") +
                            installed + " → " + latest)
                    else
                        snack(T("Estás al día (", "Up to date (") + installed + ")")
                } else if (pending) {
                    snack(if (local)
                        bundledUpdateText(installed ?: "", latest ?: "")
                    else T("Actualización disponible: ", "Update available: ") +
                        installed + " → " + latest)
                }
            }
        }.start()
    }

    private fun bundledUpdateText(installed: String, latest: String): String {
        return T("OpenCode ", "OpenCode ") + installed + " → " + latest +
            T(" disponible; toca la notificación para instalarla",
                " available; tap the notification to install it")
    }

    /** Version instalada: 1) el propio servidor la dice en /global/health
     *  (vale con y sin root, sin Termux); 2) con servidor parado solo root
     *  puede preguntar directo por nsenter. Null = no se pudo (silencio). */
    private fun queryInstalledVersion(): String? {
        return try {
            val hv = queryHealthVersion()
            if (hv != null) {
                synchronized(updDbg) {
                    updDbg.append(" health=").append(hv)
                }
                hv
            } else {
                synchronized(updDbg) {
                    updDbg.append(" servidor-parado-sin-root")
                }
                null
            }
        } catch (e: Exception) {
            null
        }
    }

    /** El servidor dice su version en /global/health: {"healthy":true,"version":"X.Y.Z"}.
     *  HTTP local, sin permisos especiales. Null si esta parado o no responde. */
    private fun queryHealthVersion(): String? {
        try {
            val c = java.net.URL("http://127.0.0.1:" + PORT + "/global/health")
                .openConnection() as HttpURLConnection
            c.connectTimeout = 5000
            c.readTimeout = 5000
            val sb = StringBuilder()
            BufferedReader(InputStreamReader(c.inputStream)).use { br ->
                var line: String?
                while (true) {
                    line = br.readLine() ?: break
                    sb.append(line)
                }
            }
            val v = JSONObject(sb.toString()).optString("version", "")
            return if (v.isEmpty()) null else parseVer(v)
        } catch (e: Exception) {
            return null
        }
    }

    /** Ultima release de anomalyco/opencode en GitHub (10s; null si no hay red). */
    private fun fetchLatestTag(): String? {
        try {
            val c = java.net.URL("https://api.github.com/repos/anomalyco/opencode/releases/latest")
                .openConnection() as HttpURLConnection
            c.setRequestProperty("User-Agent", "androc")
            c.setRequestProperty("Accept", "application/vnd.github+json")
            c.connectTimeout = 10000
            c.readTimeout = 10000
            val sb = StringBuilder()
            BufferedReader(InputStreamReader(c.inputStream)).use { br ->
                var line: String?
                while (true) {
                    line = br.readLine() ?: break
                    sb.append(line)
                }
            }
            var tag = JSONObject(sb.toString()).optString("tag_name", "")
            if (tag.startsWith("v") || tag.startsWith("V")) tag = tag.substring(1)
            return parseVer(tag)
        } catch (e: Exception) {
            return null
        }
    }

    /** Primera "X.Y[.Z]" del texto; null si no hay. */
    private fun parseVer(s: String?): String? {
        if (s == null) return null
        val m = java.util.regex.Pattern.compile("(\\d+\\.\\d+(?:\\.\\d+)?)").matcher(s)
        return if (m.find()) m.group(1) else null
    }

    /** Compara versiones: >0 si a es mayor, 0 iguales, <0 si menor. */
    private fun cmpVer(a: String, b: String): Int {
        val pa = a.split("\\.".toRegex())
        val pb = b.split("\\.".toRegex())
        for (i in 0 until Math.max(pa.size, pb.size)) {
            val x = if (i < pa.size) pa[i].toInt() else 0
            val y = if (i < pb.size) pb[i].toInt() else 0
            if (x != y) return x - y
        }
        return 0
    }

    /** Espera hasta el primer HTTP 200 real (evita ERR_EMPTY_RESPONSE en frio). */
    private fun waitForHttp(timeoutMs: Int): Boolean {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) {
            try {
                Socket().use { sock ->
                    sock.connect(InetSocketAddress(HOST, PORT), 1500)
                    sock.soTimeout = 3000
                    val out = sock.getOutputStream()
                    out.write(("GET / HTTP/1.0\r\nHost: 127.0.0.1\r\n" +
                        "Authorization: " + basicAuth() + "\r\n\r\n")
                        .toByteArray(StandardCharsets.UTF_8))
                    out.flush()
                    val r = BufferedReader(InputStreamReader(sock.getInputStream()))
                    val status = r.readLine()
                    if (status != null && status.contains("200")) return true
                }
            } catch (ignored: Exception) {
            }
            try {
                Thread.sleep(1000)
            } catch (e: InterruptedException) {
                return false
            }
        }
        return false
    }

    private fun waitForPortGone(timeoutMs: Int): Boolean {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) {
            if (!isPortOpen()) return true
            try {
                Thread.sleep(500)
            } catch (e: InterruptedException) {
                return false
            }
        }
        return !isPortOpen()
    }

    private fun waitForPort(timeoutMs: Int): Boolean {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) {
            if (isPortOpen()) return true
            try {
                Thread.sleep(500)
            } catch (e: InterruptedException) {
                return false
            }
        }
        return isPortOpen()
    }

    private fun attrColor(attr: Int): Int {
        val tv = TypedValue()
        theme.resolveAttribute(attr, tv, true)
        return tv.data
    }

    /** Punto de estado: cabecera del panel (verde encendido / rojo apagado). */
    private fun setDot(open: Boolean) {
        val col = Color.parseColor(if (open) "#4ADE80" else "#F44336")
        statusDot.backgroundTintList = ColorStateList.valueOf(col)
    }

    /** Recoloca el mini-boton donde el usuario lo dejo (con limites de pantalla).
     *  Reintenta si aun no hay medidas; cada mostrar/ocultar del boton
     *  resetea su posicion del layout, asi que se llama tras cada VISIBLE. */
    private fun restoreFabPos() {
        val prefs = getSharedPreferences("app", Context.MODE_PRIVATE)
        val x = prefs.getFloat("fab_x", Float.NaN)
        if (x.isNaN()) return
        val y = prefs.getFloat("fab_y", 0f)
        val p = fabControls.parent as View
        if (p.width == 0 || fabControls.width == 0) {
            if (fabRestoreTries++ < 20) fabControls.postDelayed({ restoreFabPos() }, 100)
            return
        }
        fabRestoreTries = 0
        fabControls.x = Math.max(0f, Math.min(x, (p.width - fabControls.width).toFloat()))
        fabControls.y = Math.max(0f, Math.min(y, (p.height - fabControls.height).toFloat()))
    }

    /** Guarda la posicion actual del mini-boton (seguro ante cierre). */
    private fun saveFabPos() {
        if (fabControls.width == 0) return
        getSharedPreferences("app", Context.MODE_PRIVATE).edit()
            .putFloat("fab_x", fabControls.x)
            .putFloat("fab_y", fabControls.y).apply()
    }

    /** La pausa manual del vigía se levanta al arrancar (si falla el arranque,
     *  el vigía en modo rearrancar puede intentarlo luego). */
    private fun clearWatchHold() {
        getSharedPreferences("app", Context.MODE_PRIVATE).edit()
            .putBoolean(ServerWatch.PREF_WD_HOLD, false).apply()
    }

    /** Vigía: permiso de avisos (Android 13+) antes de activarlo. */
    private fun ensureNotifPerm() {
        if (Build.VERSION.SDK_INT >= 33
            && ContextCompat.checkSelfPermission(this,
                Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED) {
            try {
                notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } catch (e: Exception) {
                log("Avisos: concede notificaciones a mano o el vigía no podrá avisar.")
            }
        }
    }

    /**
     * Menu del boton flotante, rehecho como hoja inferior: iconos propios,
     * secciones claras y acciones que funcionan en la linea Next (donde el
     * panel de controles no existe).
     */
    private fun showControlsMenu(anchor: View) {
        showControlsSheet()
    }

    private fun showControlsSheet() {
        val sheet = BottomSheetDialog(this)
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setPadding(0, dp(6), 0, dp(14))

        // Cabecera: nombre, version y estado real del servidor.
        val head = LinearLayout(this)
        head.orientation = LinearLayout.HORIZONTAL
        head.gravity = Gravity.CENTER_VERTICAL
        head.setPadding(dp(20), dp(6), dp(20), dp(10))
        val dot = View(this)
        dot.setBackgroundResource(if (serverOpen) R.drawable.dot_green else R.drawable.dot_red)
        val dlp = LinearLayout.LayoutParams(dp(10), dp(10))
        dlp.rightMargin = dp(10)
        head.addView(dot, dlp)
        val hcol = LinearLayout(this)
        hcol.orientation = LinearLayout.VERTICAL
        val htitle = TextView(this)
        htitle.setText("Androc " + appVersionName())
        htitle.setTextSize(17f)
        htitle.typeface = android.graphics.Typeface.DEFAULT_BOLD
        hcol.addView(htitle)
        val hsub = TextView(this)
        hsub.setText(if (serverOpen) T("Servidor abierto", "Server open")
        else T("Servidor detenido", "Server stopped"))
        hsub.setTextSize(12f)
        hsub.setTextColor(textSecondary())
        hcol.addView(hsub)
        head.addView(hcol, LinearLayout.LayoutParams(0,
            LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        root.addView(head)

        if (!chatOnly()) {
            addMenuRow(sheet, root, R.drawable.ic_panel,
                T("Panel de controles", "Controls panel"),
                T("Volver a la pantalla de inicio", "Back to the start screen"),
                { setFullscreen(false) })
        }

        addMenuGroup(root, T("Servidor", "Server"))
        addMenuRow(sheet, root, R.drawable.ic_restart,
            T("Reiniciar servidor", "Restart server"),
            T("Reinicia opencode sin cerrar la app",
                "Restarts opencode without closing the app"),
            { restartServer() })
        addMenuRow(sheet, root, R.drawable.ic_stop,
            T("Detener servidor", "Stop server"),
            T("Libera memoria; el chat queda desconectado",
                "Frees memory; the chat disconnects"),
            { stopServer() })
        if (updatePending && updateInstallable) {
            addMenuRow(sheet, root, R.drawable.ic_update,
                T("Actualizar opencode", "Update opencode"),
                updInstalled + " → " + updLatest, { startRuntimeUpdate() })
        }

        addMenuGroup(root, T("Archivos", "Files"))
        addMenuRow(sheet, root, R.drawable.ic_folder, T("Archivos", "Files"),
            T("Explorar, compartir o guardar archivos y carpetas",
                "Browse, share or save files and folders"),
            {
                var fs = filesSheet
                if (fs == null) {
                    fs = FilesSheet(this, { es, en -> T(es, en) }, { msg -> snack(msg) },
                        { intent -> exportLauncher.launch(intent) })
                    filesSheet = fs
                }
                fs.show()
            })
        addMenuRow(sheet, root, R.drawable.ic_terminal, T("Registro", "Log"),
            T("Ver, copiar o compartir lo que ha pasado",
                "View, copy or share what happened"),
            { showLogDialog() })
        addMenuRow(sheet, root, R.drawable.ic_chart, T("Consumo", "Usage"),
            T("Tokens y coste por sesión", "Tokens and cost per session"),
            { showUsageDialog() })

        addMenuGroup(root, T("Sistema", "System"))
        addMenuRow(sheet, root, R.drawable.ic_settings, T("Opciones", "Options"),
            T("Arranque, vigía, bloqueo e idioma",
                "Boot, watchdog, lock and language"),
            { showOptionsDialog() })
        if (appUpdatePending) {
            addMenuRow(sheet, root, R.drawable.ic_update,
                T("Nueva versión ", "New version ") + appUpdTag,
                T("Toca para descargar e instalar",
                    "Tap to download and install"),
                { installAppUpdateNow() })
        } else {
            addMenuRow(sheet, root, R.drawable.ic_update,
                T("Buscar actualización", "Check for updates"),
                T("Comprueba los releases de Androc", "Checks Androc releases"),
                { checkLauncherUpdate(true) })
        }
        addMenuRow(sheet, root, R.drawable.ic_bug,
            T("Reportar problema", "Report a problem"),
            T("Abre un issue en GitHub con tu descripción",
                "Opens a GitHub issue with your description"),
            { reportProblem() })

        val scroll = ScrollView(this)
        scroll.addView(root)
        sheet.setContentView(scroll)
        sheet.show()
    }

    private fun appVersionName(): String {
        return try {
            val v = packageManager.getPackageInfo(packageName, 0).versionName
            if (v == null) "" else v.replace("-androc", "")
        } catch (e: Exception) {
            ""
        }
    }

    private fun textSecondary(): Int {
        val tv = TypedValue()
        theme.resolveAttribute(android.R.attr.textColorSecondary, tv, true)
        if (tv.resourceId != 0) return getColor(tv.resourceId)
        return tv.data
    }

    private fun addMenuGroup(root: LinearLayout, label: String) {
        val tv = TextView(this)
        tv.setText(label.uppercase(Locale.getDefault()))
        tv.setTextSize(11f)
        tv.letterSpacing = 0.08f
        tv.typeface = android.graphics.Typeface.DEFAULT_BOLD
        tv.setTextColor(textSecondary())
        tv.setPadding(dp(22), dp(12), dp(20), dp(4))
        root.addView(tv)
    }

    private fun addMenuRow(sheet: BottomSheetDialog, root: LinearLayout, icon: Int,
                           title: String, subtitle: String?, action: Runnable) {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(dp(20), dp(10), dp(16), dp(10))
        val bg = TypedValue()
        theme.resolveAttribute(android.R.attr.selectableItemBackground, bg, true)
        row.setBackgroundResource(bg.resourceId)
        row.isClickable = true

        val iv = ImageView(this)
        iv.setImageResource(icon)
        iv.setColorFilter(textSecondary())
        val ilp = LinearLayout.LayoutParams(dp(24), dp(24))
        ilp.rightMargin = dp(16)
        row.addView(iv, ilp)

        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        val tt = TextView(this)
        tt.setText(title)
        tt.setTextSize(15f)
        col.addView(tt)
        if (subtitle != null && subtitle.isNotEmpty()) {
            val st = TextView(this)
            st.setText(subtitle)
            st.setTextSize(11f)
            st.setTextColor(textSecondary())
            col.addView(st)
        }
        row.addView(col, LinearLayout.LayoutParams(0,
            LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        row.setOnClickListener {
            try {
                sheet.dismiss()
            } catch (ignored: Exception) {
            }
            action.run()
        }
        root.addView(row)
    }

    /** Opciones de arranque y vigía. Cada una trae su definición (ES/EN);
     *  tocar el valor la cambia. Todo apagado por defecto: no gasta nada. */
    private fun showOptionsDialog() {
        val up = getSharedPreferences("app", Context.MODE_PRIVATE)
        updatePending = up.getBoolean("upd_pending", false)
        updateInstallable = !LocalRuntime.available(this)
        updInstalled = up.getString("upd_installed", "") ?: ""
        updLatest = up.getString("upd_latest", "") ?: ""
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        val p = dp(16)
        root.setPadding(p, p, p, p)
        // Con 5 filas ya no cabe en pantalla: scroll para llegar abajo.
        val scroll = ScrollView(this)
        scroll.addView(root)
        val dlg = arrayOfNulls<AlertDialog>(1)
        val refresh = {
            dlg[0]?.dismiss()
            showOptionsDialog()
        }
        addOptionRow(root,
            T("Arrancar al encender", "Start on boot"),
            T("Al encender el móvil arranca el servidor solo, sin abrir la app." +
                " Apagado no gasta nada; encendido gasta lo mismo que tener el chat abierto.",
                "On phone boot, starts the server alone without opening the app." +
                    " Off costs nothing; on costs the same as having the chat open."),
            if (ServerWatch.bootOn(this)) T("SÍ", "ON") else T("NO", "OFF"),
            {
                val now = !ServerWatch.bootOn(this)
                getSharedPreferences("app", Context.MODE_PRIVATE).edit()
                    .putBoolean(ServerWatch.PREF_BOOT, now).apply()
                snack(if (now) T("Arranque activado", "Boot start enabled")
                else T("Arranque desactivado", "Boot start disabled"))
                refresh()
            })
        val wm = ServerWatch.wdMode(this)
        addOptionRow(root,
            T("Vigía del servidor", "Server watchdog"),
            T("Mira cada X minutos si el servidor responde. Avisar: te notifica si cayó." +
                " Rearrancar: lo levanta solo. Apagado no hace nada.",
                "Checks every X minutes whether the server answers. Notify: tells you if it died." +
                    " Restart: brings it back up alone. Off does nothing."),
            if ("off" == wm) T("OFF", "OFF")
            else if ("notify" == wm) T("Avisar", "Notify") else T("Rearrancar", "Restart"),
            {
                val cur = ServerWatch.wdMode(this)
                val next = if ("off" == cur) "notify"
                else if ("notify" == cur) "restart" else "off"
                getSharedPreferences("app", Context.MODE_PRIVATE).edit()
                    .putString(ServerWatch.PREF_WD_MODE, next).apply()
                ServerWatch.arm(this)
                if ("off" != next) ensureNotifPerm()
                snack(T("Vigía: ", "Watchdog: ") + next)
                refresh()
            })
        addOptionRow(root,
            T("Intervalo del vigía", "Watchdog interval"),
            T("Cada cuánto mira el vigía. Usa la alarma inexacta del sistema (barata);" +
                " en sueño profundo puede tardar más. Parar el servidor a mano lo pausa" +
                " hasta el próximo arranque.",
                "How often the watchdog checks. Uses the system's inexact alarm (cheap);" +
                    " in deep sleep it may lag. Stopping the server by hand pauses it" +
                    " until the next start."),
            ServerWatch.wdMin(this).toString() + T(" min", " min"),
            {
                val cur = ServerWatch.wdMin(this)
                val next = if (cur == 15) 30 else if (cur == 30) 60 else 15
                getSharedPreferences("app", Context.MODE_PRIVATE).edit()
                    .putInt(ServerWatch.PREF_WD_MIN, next).apply()
                ServerWatch.arm(this)
                snack(T("Intervalo: ", "Interval: ") + next + T(" min", " min"))
                refresh()
            })
        addOptionRow(root,
            T("Root (su)", "Root (su)"),
            T("Si el movil tiene root, el agente puede ejecutar comandos con su" +
                " (Magisk/KernelSU piden permiso). Apagado no pide nada." +
                " Si no aparece el aviso, pulsa Conceder.",
                "If the phone is rooted, the agent can run commands via su" +
                    " (Magisk/KernelSU ask). Off never prompts." +
                    " If no prompt appears, tap Grant."),
            if ("no" == RootShell.state(this)) T("Sin su", "No su")
            else if (!RootShell.enabled(this)) T("OFF", "OFF")
            else if ("on" == RootShell.state(this)) T("Si", "ON")
            else if ("denied" == RootShell.state(this)) T("Conceder", "Grant")
            else T("Pedir", "Ask"),
            {
                if (!RootShell.available()) {
                    snack(T("Este movil no tiene su", "This phone has no su"))
                    return@addOptionRow
                }
                val st = RootShell.state(this)
                val on = RootShell.enabled(this)
                if (on && "on" == st) {
                    RootShell.setEnabled(this, false)
                    snack(T("Root desactivado", "Root disabled"))
                    refresh()
                    return@addOptionRow
                }
                if (on && "denied" == st) {
                    showRootGrantHelp()
                    return@addOptionRow
                }
                if (!on) RootShell.setEnabled(this, true)
                snack(T("Pidiendo root...", "Asking for root..."))
                Thread({
                    val ok = RootShell.request(this)
                    if (ok) LocalRuntime.ensureSdcardMount(this)
                    runOnUiThread {
                        if (ok) {
                            snack(T("Root concedido", "Root granted"))
                            refresh()
                        } else if (RootShell.managerAvailable(this)) {
                            // Magisk 31+ ya no muestra el dialogo reactivo.
                            showRootGrantHelp()
                        } else {
                            snack(T("Root denegado", "Root denied"))
                            refresh()
                        }
                    }
                }, "su-request").start()
            })
        addOptionRow(root,
            T("Bloqueo de app", "App lock"),
            T("Pide el desbloqueo del móvil (PIN, patrón, huella) una vez al entrar al chat." +
                " Apagado por defecto; si tu móvil no tiene bloqueo, te manda a crearlo.",
                "Asks for the phone unlock (PIN, pattern, fingerprint) once when opening the chat." +
                    " Off by default; if your phone has no lock, it sends you to create one."),
            if (lockOn()) T("SÍ", "ON") else T("NO", "OFF"),
            {
                if (!lockOn()) {
                    val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
                    if (km == null || !km.isDeviceSecure) {
                        snack(T("Tu móvil no tiene bloqueo: créalo primero",
                            "Your phone has no lock: create one first"))
                        try {
                            startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))
                        } catch (e: Exception) {
                            log("Abre manual: Ajustes > Seguridad > Bloqueo de pantalla.")
                        }
                        return@addOptionRow
                    }
                }
                val now = !lockOn()
                getSharedPreferences("app", Context.MODE_PRIVATE).edit()
                    .putBoolean("app_lock", now).apply()
                if (!now) unlockedRun = false
                snack(if (now) T("Bloqueo activado", "Lock enabled")
                else T("Bloqueo desactivado", "Lock disabled"))
                refresh()
            })
        dlg[0] = MaterialAlertDialogBuilder(this)
            .setTitle(T("Opciones", "Options"))
            .setView(scroll)
            .setNegativeButton(T("Cerrar", "Close"), null)
            .show()
        optionsDialog = dlg[0]
        dlg[0]?.setOnDismissListener { d ->
            if (optionsDialog === dlg[0]) optionsDialog = null
        }
    }

    /** Magisk 31+ retiro el aviso reactivo: el root se concede a mano en
     *  Superuser (+). Se explica una vez y se abre esa pantalla. */
    private fun showRootGrantHelp() {
        val prefs = getSharedPreferences("app", Context.MODE_PRIVATE)
        if (prefs.getBoolean("root_grant_help", false)) {
            openRootManager()
            return
        }
        val legacy = RootShell.magiskLegacy(this)
        val magisk = RootShell.magiskVersion(this) > 0
        val msg = if (legacy)
            T("Magisk deberia mostrar un aviso al pedir root.\n\n" +
                "Si no aparece, abre Superuser y activa OpenCode en la lista.\n" +
                "Ahora te llevo a Superuser. Al volver, la app comprobara el permiso sola.",
                "Magisk should show a prompt when root is requested.\n\n" +
                    "If it does not appear, open Superuser and enable OpenCode in the list.\n" +
                    "I will take you to Superuser. When you come back, the app will check by itself.")
        else if (magisk)
            T("Magisk 31.1 y posteriores ya no preguntan al abrir una app.\n\n" +
                "1. Pulsa el boton + (Grant Superuser), abajo a la derecha.\n" +
                "2. Elige OpenCode en la lista.\n" +
                "3. Vuelve aqui: la app comprobara el permiso sola.",
                "Magisk 31.1 and later no longer prompt when an app opens.\n\n" +
                    "1. Tap the + button (Grant Superuser) at the bottom right.\n" +
                    "2. Pick OpenCode from the list.\n" +
                    "3. Come back here: the app will check the permission by itself.")
        else
            T("Tu gestor de root deberia preguntar al pedir root.\n\n" +
                "Si no aparece, abre el gestor y concede OpenCode a mano.\n" +
                "Ahora te llevo alli. Al volver, la app comprobara el permiso sola.",
                "Your root manager should prompt when root is requested.\n\n" +
                    "If it does not appear, open the manager and grant OpenCode manually.\n" +
                    "I will take you there. When you come back, the app will check by itself.")
        MaterialAlertDialogBuilder(this)
            .setTitle(T("Conceder root", "Grant root"))
            .setMessage(msg)
            .setPositiveButton(T("Abrir gestor", "Open manager")) { d, w ->
                prefs.edit().putBoolean("root_grant_help", true).apply()
                openRootManager()
            }
            .setNegativeButton(T("Cancelar", "Cancel"), null)
            .show()
    }

    /** Lleva al usuario al gestor de root (Magisk > Superuser) y deja el
     *  reintento armado. */
    private fun openRootManager() {
        if (!RootShell.openManager(this)) {
            snack(T("Abre tu gestor de root y concede root a OpenCode",
                "Open your root manager and grant root to OpenCode"))
            return
        }
        rootGrantPending = true
        if (RootShell.magiskLegacy(this)) {
            snack(T("Activa OpenCode en Superuser", "Enable OpenCode in Superuser"))
        } else if (RootShell.magiskVersion(this) > 0) {
            snack(T("En Magisk: + y elige OpenCode", "In Magisk: + and pick OpenCode"))
        } else {
            snack(T("Concede OpenCode en el gestor", "Grant OpenCode in the manager"))
        }
    }

    private fun addOptionRow(root: LinearLayout, title: String,
                             def: String, value: String, onTap: Runnable) {

        val t = TextView(this)
        t.setText(title)
        t.typeface = android.graphics.Typeface.DEFAULT_BOLD
        t.setTextSize(15f)
        root.addView(t)
        val d = TextView(this)
        d.setText(def)
        d.setTextSize(12f)
        root.addView(d)
        val b = MaterialButton(this)
        b.setText(value)
        b.isSingleLine = false
        b.maxLines = 3
        b.setOnClickListener { onTap.run() }
        root.addView(b)
        val s = View(this)
        s.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(12))
        root.addView(s)
    }

    /**
     * Reportar problema: una caja para escribir qué pasó y un interruptor
     * para adjuntar el registro real. Abre un issue nuevo en el repositorio
     * de Androc con un cuerpo corto y legible (sin plantillas raras).
     */
    private fun reportProblem() {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        val p = dp(20)
        box.setPadding(p, dp(8), p, 0)

        val what = EditText(this)
        what.setHint(T("¿Qué pasaba? ¿Qué esperabas que pasara?",
            "What happened? What did you expect?"))
        what.minLines = 3
        what.gravity = Gravity.TOP or Gravity.START
        what.inputType = InputType.TYPE_CLASS_TEXT or
            InputType.TYPE_TEXT_FLAG_MULTI_LINE or
            InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        box.addView(what)

        val attach = CheckBox(this)
        attach.setText(T("Adjuntar datos del dispositivo y registro",
            "Attach device info and log"))
        attach.isChecked = true
        box.addView(attach)

        val note = TextView(this)
        note.setText(T("Se abrirá GitHub en el navegador; revisa el texto antes de enviarlo.",
            "GitHub will open in the browser; review the text before sending."))
        note.setTextSize(11f)
        note.setTextColor(textSecondary())
        note.setPadding(0, dp(4), 0, 0)
        box.addView(note)

        MaterialAlertDialogBuilder(this)
            .setTitle(T("Reportar problema", "Report a problem"))
            .setView(box)
            .setPositiveButton(T("Abrir en GitHub", "Open on GitHub")) { d, w ->
                val text = what.text?.toString()?.trim() ?: ""
                openIssue(text, attach.isChecked)
            }
            .setNeutralButton(T("Copiar", "Copy")) { d, w ->
                val text = what.text?.toString()?.trim() ?: ""
                try {
                    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("androc-report",
                        reportBody(text, attach.isChecked)))
                    snack(T("Reporte copiado", "Report copied"))
                } catch (e: Exception) {
                    snack(T("No se pudo copiar", "Could not copy"))
                }
            }
            .setNegativeButton(T("Cancelar", "Cancel"), null)
            .show()
    }

    private fun reportBody(description: String, withLog: Boolean): String {
        val b = StringBuilder()
        b.append(if (description.isEmpty())
            T("(describe aquí el problema)", "(describe the problem here)")
        else description).append("\n\n---\n")
        b.append("- Androc: ").append(appVersionName()).append('\n')
        b.append("- Android: ").append(Build.VERSION.RELEASE)
            .append(" (SDK ").append(Build.VERSION.SDK_INT).append(")\n")
        b.append("- Dispositivo: ").append(Build.MANUFACTURER)
            .append(' ').append(Build.MODEL).append('\n')
        b.append("- Servidor: ").append(if (serverOpen)
            T("abierto", "open") else T("detenido", "stopped")).append('\n')
        b.append("- opencode: ").append(getSharedPreferences("app", Context.MODE_PRIVATE)
            .getString("upd_installed", "?")).append('\n')
        if (withLog) {
            var logText = redactSecrets(AppLog.read(this))
            if (logText.length > 4000) {
                logText = "…(recortado)…\n" + logText.substring(logText.length - 4000)
            }
            if (logText.isNotEmpty()) {
                b.append("\n<details><summary>Registro</summary>\n\n```\n")
                    .append(logText).append("```\n</details>\n")
            }
        }
        return b.toString()
    }

    private fun openIssue(description: String, withLog: Boolean) {
        var title = if (description.isEmpty())
            T("Reporte Androc ", "Androc report ") + appVersionName()
        else description.split("\n")[0]
        if (title.length > 90) title = title.substring(0, 90) + "…"
        try {
            val url = "https://github.com/" + REPORT_REPO + "/issues/new?title=" +
                java.net.URLEncoder.encode(title, "UTF-8") +
                "&body=" + java.net.URLEncoder.encode(
                    reportBody(description, withLog), "UTF-8")
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: Exception) {
            snack(T("No se pudo abrir el navegador", "Could not open the browser"))
        }
    }

    /** Tapa claves/tokens del texto antes de que salga del movil. */
    private fun redactSecrets(s: String?): String {
        if (s == null) return ""
        var r = s
        r = r.replace(Regex("(?i)\\bsk-[A-Za-z0-9\\-_]{8,}"), "sk-***")
        r = r.replace(Regex("\\bghp_[A-Za-z0-9_]{8,}"), "ghp_***")
        r = r.replace(Regex("(?i)Bearer\\s+[A-Za-z0-9\\-_.~+/=]{6,}"), "Bearer ***")
        r = r.replace(Regex("(?i)(\"(api[_-]?key|token|secret|password|authorization)\"\\s*:\\s*\")[^\"]+\""),
            "\$1***\"")
        r = r.replace(Regex("(?i)\\b(api[_-]?key|token|secret|password)\\s*=\\s*\\S+"), "\$1=***")
        return r
    }

    /** Pasos del primer arranque: el boton grande va oscurecido hasta que los
     *  5 esten en verde; debajo se ve su estado (punto rojo/verde, sin botones).
     *  Todo se detecta solo al volver de Ajustes/Termux (refreshStepStatus). */
    /** El comando de setup quedo pegado/lanzado (la prueba fina es el primer
     *  arranque con exito). Sin esto, tras pegar el setup el boton seguiria
     *  oscurecido esperando una prueba que aun no se puede pedir. */
    private fun openAllFilesSettings() {
        try {
            startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:" + packageName)))
        } catch (e: Exception) {
            log("Abre manual: Ajustes > Apps > Androc > Todos los archivos.")
        }
    }

    /** Punto rojo (falta) / verde (hecho). Solo estado: sin botones. */
    /** Consumo de cuota: lee las sesiones de la API local (no depende del widget
     *  de la web, que en anonimo se queda girando). Muestra tokens, coste y fecha;
     *  permite borrar con confirmacion. */
    private fun showUsageDialog() {
        snack(T("Leyendo consumo…", "Reading usage…"))
        Thread {
            var body = "[]"
            try {
                val u = java.net.URL(URL + "/api/session")
                val c = u.openConnection() as HttpURLConnection
                c.setRequestProperty("Authorization", basicAuth())
                c.connectTimeout = 5000
                c.readTimeout = 8000
                val sc = java.util.Scanner(c.inputStream, "UTF-8")
                    .useDelimiter("\\A")
                body = if (sc.hasNext()) sc.next() else "[]"
                sc.close()
            } catch (e: Exception) {
                val err = e.message.toString()
                runOnUiThread {
                    snack(T("Sin servidor: arráncalo primero", "No server: start it first") +
                        " (" + err + ")")
                }
                return@Thread
            }
            runOnUiThread { showUsageList(body) }
        }.start()
    }

    private fun fmtTok(n: Long): String {
        return try {
            String.format(Locale.getDefault(), "%,d", n)
        } catch (e: Exception) {
            n.toString()
        }
    }

    private fun fmtCost(c: Double): String {
        return try {
            String.format(Locale.US, "\$%.2f", c)
        } catch (e: Exception) {
            "\$?"
        }
    }

    private fun fmtDate(ms: Long): String {
        return try {
            java.text.SimpleDateFormat("dd/MM HH:mm",
                Locale.getDefault()).format(java.util.Date(ms))
        } catch (e: Exception) {
            ""
        }
    }

    private fun showUsageList(body: String) {
        if (usageDlg != null) {
            try {
                usageDlg?.dismiss()
            } catch (ignored: Exception) {
            }
            usageDlg = null
        }
        // v2 devuelve {"data":[...], "cursor":...}; v1 devolvía un array.
        var arr: JSONArray? = null
        try {
            arr = JSONArray(body)
        } catch (ignored: Exception) {
        }
        if (arr == null) {
            try {
                arr = JSONObject(body).optJSONArray("data")
            } catch (ignored: Exception) {
            }
        }
        if (arr == null) {
            snack(T("Respuesta rara del servidor", "Odd server answer"))
            return
        }
        val rows = ArrayList<JSONObject>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i)
            if (o != null) rows.add(o)
        }
        rows.sortWith { a, b -> usageTokens(b).compareTo(usageTokens(a)) }
        var tIn = 0L
        var tOut = 0L
        var tRe = 0L
        var tCache = 0L
        var tCost = 0.0
        for (o in rows) {
            val tk = o.optJSONObject("tokens")
            if (tk != null) {
                tIn += tk.optLong("input", 0)
                tOut += tk.optLong("output", 0)
                tRe += tk.optLong("reasoning", 0)
                val tc = tk.optJSONObject("cache")
                if (tc != null) tCache += tc.optLong("read", 0)
            }
            tCost += o.optDouble("cost", 0.0)
        }
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        val p = dp(16)
        root.setPadding(p, p, p, p)
        val total = TextView(this)
        total.typeface = android.graphics.Typeface.DEFAULT_BOLD
        total.setTextSize(15f)
        total.setText(T("Total: ", "Total: ") + fmtTok(tIn + tOut + tRe) +
            T(" tokens · ", " tokens · ") + fmtCost(tCost))
        root.addView(total)
        val sub = TextView(this)
        sub.setTextSize(12f)
        sub.setText(T("Entrada ", "In ") + fmtTok(tIn) + T(" · salida ", " · out ") +
            fmtTok(tOut) + T(" · razonamiento ", " · reasoning ") + fmtTok(tRe) +
            T(" · caché ", " · cache ") + fmtTok(tCache))
        root.addView(sub)
        val sep = View(this)
        sep.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(12))
        root.addView(sep)
        if (rows.isEmpty()) {
            val none = TextView(this)
            none.setText(T("Sin sesiones.", "No sessions."))
            root.addView(none)
        }
        for (o in rows) {
            val sid = o.optString("id", "")
            val title = o.optString("title", T("Sin título", "Untitled"))
            val tk = o.optJSONObject("tokens")
            val tin = if (tk == null) 0L else tk.optLong("input", 0)
            val tou = if (tk == null) 0L else tk.optLong("output", 0)
            val tre = if (tk == null) 0L else tk.optLong("reasoning", 0)
            var tca = 0L
            if (tk != null && tk.optJSONObject("cache") != null) {
                tca = tk.optJSONObject("cache")!!.optLong("read", 0)
            }
            val cost = o.optDouble("cost", 0.0)
            var upd = 0L
            val tm = o.optJSONObject("time")
            if (tm != null) upd = tm.optLong("updated", tm.optLong("created", 0))
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            val tt = TextView(this)
            tt.setTextSize(14f)
            tt.typeface = android.graphics.Typeface.DEFAULT_BOLD
            tt.maxLines = 1
            tt.ellipsize = android.text.TextUtils.TruncateAt.END
            tt.layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT)
            tt.setText(title)
            val ts = TextView(this)
            ts.setTextSize(12f)
            ts.setText(fmtTok(tin + tou + tre) + T(" tokens · ", " tokens · ") +
                fmtCost(cost) + (if (tca > 0) T(" · caché ", " · cache ") + fmtTok(tca) else "") +
                (if (upd > 0) " · " + fmtDate(upd) else ""))
            val col = LinearLayout(this)
            col.orientation = LinearLayout.VERTICAL
            col.layoutParams = LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            col.addView(tt)
            col.addView(ts)
            row.addView(col)
            val del = MaterialButton(this)
            del.setText(T("Borrar", "Delete"))
            del.setOnClickListener { confirmDeleteSession(sid, title) }
            row.addView(del)
            root.addView(row)
            val s2 = View(this)
            s2.layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(8))
            root.addView(s2)
        }
        val sv = ScrollView(this)
        sv.layoutParams = android.widget.FrameLayout.LayoutParams(
            android.widget.FrameLayout.LayoutParams.MATCH_PARENT, dp(420))
        sv.addView(root)
        usageDlg = MaterialAlertDialogBuilder(this)
            .setTitle(T("Consumo", "Usage"))
            .setView(sv)
            .setNegativeButton(T("Cerrar", "Close"), null)
            .show()
    }

    private fun usageTokens(o: JSONObject): Long {
        val tk = o.optJSONObject("tokens") ?: return 0
        return tk.optLong("input", 0) + tk.optLong("output", 0) + tk.optLong("reasoning", 0)
    }

    private fun confirmDeleteSession(sid: String?, title: String) {
        if (sid == null || sid.isEmpty()) return
        MaterialAlertDialogBuilder(this)
            .setTitle(T("Borrar chat", "Delete chat"))
            .setMessage(T("¿Borrar del servidor «" + title + "»? No se puede deshacer.",
                "Delete «" + title + "» from the server? Cannot be undone."))
            .setPositiveButton(T("Borrar", "Delete")) { d, w -> deleteSession(sid) }
            .setNegativeButton(T("Cancelar", "Cancel"), null)
            .show()
    }

    private fun deleteSession(sid: String) {
        snack(T("Borrando…", "Deleting…"))
        Thread {
            try {
                val u = java.net.URL(URL + "/api/session/" + sid)
                val c = u.openConnection() as HttpURLConnection
                c.setRequestProperty("Authorization", basicAuth())
                c.requestMethod = "DELETE"
                c.connectTimeout = 5000
                c.readTimeout = 8000
                val code = c.responseCode
                if (code !in 200..299) throw Exception("HTTP " + code)
                runOnUiThread { showUsageDialog() }
            } catch (e: Exception) {
                runOnUiThread {
                    snack(T("No se pudo borrar", "Could not delete") +
                        " (" + e.message.toString() + ")")
                }
            }
        }.start()
    }

    /** El registro en un dialogo (copiar / limpiar / cerrar) sin salir del chat. */
    private fun showLogDialog() {
        if (logDlg != null) {
            try {
                logDlg?.dismiss()
            } catch (ignored: Exception) {
            }
            logDlg = null
        }
        val text = AppLog.read(this)
        val shown = if (text.isEmpty())
            T("Todavía no hay nada en el registro.\nAbre el chat y vuelve a mirar.",
                "Nothing in the log yet.\nOpen the chat and look again.")
        else text

        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        val clear = TextView(this)
        clear.setText(T("Limpiar registro", "Clear log"))
        clear.setTextSize(13f)
        clear.setPadding(dp(20), dp(8), dp(20), dp(8))
        clear.setOnClickListener {
            MaterialAlertDialogBuilder(this)
                .setTitle(T("¿Limpiar el registro?", "Clear the log?"))
                .setPositiveButton(T("Limpiar", "Clear")) { d, w ->
                    AppLog.clear(this)
                    showLogDialog()
                }
                .setNegativeButton(T("Cancelar", "Cancel"), null)
                .show()
        }
        box.addView(clear)

        val sv = ScrollView(this)
        sv.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(420))
        val tv = TextView(this)
        tv.setText(shown)
        tv.typeface = android.graphics.Typeface.MONOSPACE
        tv.setTextSize(11f)
        val p = dp(16)
        tv.setPadding(p, 0, p, p)
        tv.setTextIsSelectable(true)
        sv.addView(tv)
        box.addView(sv)

        logDlg = MaterialAlertDialogBuilder(this)
            .setTitle(T("Registro", "Log"))
            .setView(box)
            .setPositiveButton(T("Compartir", "Share")) { d, w -> shareLog() }
            .setNeutralButton(T("Copiar", "Copy")) { d, w ->
                try {
                    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("androc-log", text))
                    snack(T("Registro copiado", "Log copied"))
                } catch (e: Exception) {
                    snack(T("No se pudo copiar", "Could not copy"))
                }
            }
            .setNegativeButton(T("Cerrar", "Close"), null)
            .show()
    }

    /** Comparte el archivo de registro real (FileProvider). */
    private fun shareLog() {
        try {
            val f = AppLog.file(this)
            if (f == null || !f.exists()) {
                snack(T("El registro está vacío", "The log is empty"))
                return
            }
            val uri = FileProvider.getUriForFile(this,
                packageName + ".fileprovider", f)
            val send = Intent(Intent.ACTION_SEND)
            send.type = "text/plain"
            send.putExtra(Intent.EXTRA_STREAM, uri)
            send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            startActivity(Intent.createChooser(send, T("Compartir registro", "Share log")))
        } catch (e: Exception) {
            snack(T("No se pudo compartir el registro", "Could not share the log"))
        }
    }

    /** Funde el splash y hace entrar el contenido desde abajo (una sola vez). */
    private fun hideSplash() {
        if (splashDone) return
        splashDone = true
        retryAttempt = 0
        val retry = pendingRetry
        if (retry != null) {
            Handler(Looper.getMainLooper()).removeCallbacks(retry)
            pendingRetry = null
        }
        splashRetry?.visibility = View.GONE
        // Tiempo minimo en pantalla para que no parpadee.
        val wait = Math.max(0L, 900 - (SystemClock.uptimeMillis() - splashStart))
        Handler(Looper.getMainLooper()).postDelayed({
            val sp = splash
            if (sp != null) {
                sp.animate().alpha(0f).setDuration(350)
                    .withEndAction {
                        sp.visibility = View.GONE
                        fabControls.visibility = if (fullscreen) View.VISIBLE else View.GONE
                        if (fullscreen) {
                            fabControls.post { restoreFabPos() }
                            fabControls.scaleX = 0f
                            fabControls.scaleY = 0f
                            fabControls.animate().scaleX(1f).scaleY(1f)
                                .setStartDelay(100).setDuration(300).start()
                        }
                        val message = pendingSplashSnack
                        if (message != null) {
                            pendingSplashSnack = null
                            // El aviso de pantalla completa caduca si ya se volvio al panel.
                            if (message.startsWith("Pantalla completa") && !fullscreen) return@withEndAction
                            Handler(Looper.getMainLooper())
                                .postDelayed({
                                    Snackbar.make(web, message,
                                        Snackbar.LENGTH_SHORT).show()
                                }, 180)
                        }
                    }.start()
            }
            if (!chatOnly()) {
                boxContent.animate().alpha(1f).translationY(0f)
                    .setDuration(400).setInterpolator(DecelerateInterpolator()).start()
            }
        }, wait)
    }

    private fun setSplashStatus(m: String) {
        runOnUiThread {
            if (!splashDone && splashStatus != null) splashStatus?.setText(m)
        }
    }

    /**
     * Botones de accion segun estado: en el panel se muestra EXACTAMENTE uno:
     * "Iniciar y abrir" (servidor parado) o "Abrir chat" (servidor abierto).
     * En pantalla completa ninguno (el chat manda).
     */
    private fun refreshActionButtons() {
        val panel = !fullscreen
        btnStart.visibility = if (panel && !serverOpen) View.VISIBLE else View.GONE
        btnOpen.visibility = if (panel && serverOpen) View.VISIBLE else View.GONE
        refreshUpdateBtn()
    }

    /** El boton Actualizar solo existe si hay update: si no, desaparece.
     *  Con update muestra las versiones (instalada → ultima). */
    private fun refreshUpdateBtn() {
        // Panel sin botones: el estado del update vive en el menu del FAB.
        refreshAppUpdateBtn()
    }

    /** OpenCode 现在随 APK 内置；运行时更新不再走市场。 */
    private fun maybeNotifyOpencode(pending: Boolean, installed: String, latest: String) {
        try {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager?
            nm?.cancel(ServerWatch.NID_OC)
        } catch (ignored: Exception) {
        }
    }

    /** Notificacion de launcher nuevo (una vez por version; si el aviso no
     *  llego a mostrarse no se marca y se reintenta en la proxima apertura). */
    private fun maybeNotifyApp(tag: String) {
        try {
            val p = getSharedPreferences("app", Context.MODE_PRIVATE)
            if (tag == p.getString("appupd_notified", "")) return
            if (ServerWatch.notifyId(this, ServerWatch.NID_APP,
                    T("Nueva versión de la app", "New app version"),
                    T("Disponible ", "Available ") + tag + T(": abre la app para descargarla",
                        ": open the app to download it"))) {
                p.edit().putString("appupd_notified", tag).apply()
            } else {
                askNotifPermission()
            }
        } catch (ignored: Exception) {
        }
    }

    /** Pide POST_NOTIFICATIONS (una vez por sesion) si hace falta. */
    private fun askNotifPermission() {
        if (Build.VERSION.SDK_INT < 33) return
        if (ContextCompat.checkSelfPermission(this,
                Manifest.permission.POST_NOTIFICATIONS)
            == PackageManager.PERMISSION_GRANTED) return
        if (notifPermTried) return
        notifPermTried = true
        try {
            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } catch (ignored: Exception) {
        }
    }

    /** "Todos los archivos" no se puede pedir con un dialogo desde Android 11:
     *  hay que abrir el ajuste de la app. Se lleva al usuario directamente y, si
     *  el permiso ya esta dado, el arranque que estaba esperando continua solo. */
    private fun askAllFilesAccess() {
        if (Build.VERSION.SDK_INT < 30) return
        if (hasAllFilesAccess()) {
            onAllFilesAccessReady()
            return
        }
        if (filesPermTried) return
        // Si el aviso de notificaciones sigue en pantalla, se espera a que el
        // usuario conteste (si no, los dos dialogos se pisan).
        if (notifDialogPending()) return
        filesPermTried = true
        filesAskPending = true
        log("Abro Ajustes: esta app necesita 'todos los archivos' para que el agente" +
            " lea y escriba tus archivos. Activa el interruptor y vuelve.")
        openAllFilesSettings()
    }

    /** Al volver de Ajustes: si ya hay permiso, se arranca lo que estaba esperando. */
    private fun onAllFilesAccessReady() {
        if (!pendingStartAfterPerms) return
        pendingStartAfterPerms = false
        startServerSequence()
    }

    /** El aviso del sistema de notificaciones esta todavia en pantalla. */
    private fun notifDialogPending(): Boolean {
        if (Build.VERSION.SDK_INT < 33) return false
        if (notifPermAnswered) return false
        return ContextCompat.checkSelfPermission(this,
            Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
    }

    /** Chequeo del launcher: pinta la cache al instante y refresca contra
     *  GitHub en cada entrada (minimo 60 s entre intentos por la API). */
    private fun checkLauncherUpdate(verbose: Boolean) {
        val p = getSharedPreferences("app", Context.MODE_PRIVATE)
        val cTag = p.getString("appupd_tag", "") ?: ""
        val cUrl = p.getString("appupd_url", "") ?: ""
        if (cTag.isNotEmpty() && cUrl.isNotEmpty()) applyLauncherCache(cTag, cUrl)
        val last = p.getLong("appupd_try", 0)
        if (!verbose && System.currentTimeMillis() - last < 60_000) return
        p.edit().putLong("appupd_try", System.currentTimeMillis()).apply()
        Thread {
            val rel = UpdateCheck.launcherRelease()
            if (rel == null) {
                runOnUiThread {
                    if (verbose) snack(T("No se pudo comprobar la actualización",
                        "Could not check for updates"))
                }
                return@Thread
            }
            val tag = rel[0]
            val url = rel[1]
            getSharedPreferences("app", Context.MODE_PRIVATE).edit()
                .putLong("appupd_ts", System.currentTimeMillis())
                .putString("appupd_tag", tag)
                .putString("appupd_url", url)
                .putString("appupd_ver", UpdateCheck.appVersion(this)).apply()
            runOnUiThread {
                applyLauncherCache(tag, url)
                if (verbose && !appUpdatePending)
                    snack(T("No hay actualizaciones", "No updates available"))
            }
        }.start()
    }

    /** El pendiente se deriva de la version instalada: tras instalar el APK
     *  nuevo el boton desaparece solo aunque la cache siga fresca. */
    private fun applyLauncherCache(tag: String?, url: String?) {
        var cur = UpdateCheck.parseVer(UpdateCheck.appVersion(this))
        if (cur == null) cur = ""
        appUpdatePending = tag != null && tag.isNotEmpty() && cur.isNotEmpty()
            && UpdateCheck.cmpVer(tag, cur) > 0 && url != null && url.isNotEmpty()
        appUpdTag = if (appUpdatePending) tag!! else ""
        appUpdUrl = if (appUpdatePending) url!! else ""
        refreshAppUpdateBtn()
        if (appUpdatePending) {
            maybeNotifyApp(tag!!)
        } else {
            try {
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager?
                nm?.cancel(ServerWatch.NID_APP)
            } catch (ignored: Exception) {
            }
        }
    }

    private fun refreshAppUpdateBtn() {
        // Sin boton en el panel: el aviso va en el menu del FAB/notificacion.
    }

    /**
     * Baja o reanuda el APK del launcher en AppUpdateService. El .part/.apk
     * queda en getExternalFilesDir("updates") y sobrevive a cancelar el
     * instalador o matar la app; un segundo toque no vuelve a descargar.
     */
    private fun downloadAppUpdate(url: String, tag: String) {
        val apk = appUpdateFile(tag)
        if (isValidUpdateApk(apk)) {
            getSharedPreferences("app", Context.MODE_PRIVATE).edit()
                .putString("app_apk", apk!!.name).apply()
            installAppUpdate()
            return
        }
        AppUpdateService.start(this, url, tag)
        log("Descargando/reanudando nueva versión " + tag + " ...")
        snack(T("Descargando o reanudando actualización...",
            "Downloading or resuming update..."))
    }

    /** Abre el permiso 'instalar apps desconocidas'. En algunos moviles la
     *  pantalla directa no existe: entonces abre los detalles de la app
     *  (ahi esta el mismo interruptor). Nunca falla en silencio. */
    private fun openUnknownSourcesSettings() {
        try {
            startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:" + packageName)))
        } catch (e: Exception) {
            try {
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + packageName)))
                snack(T("Activa 'Instalar apps desconocidas' y vuelve",
                    "Enable 'Install unknown apps' and come back"))
            } catch (e2: Exception) {
                log("Abre manual: Ajustes > Apps > Androc > Instalar apps desconocidas.")
            }
        }
    }

    /** Abre el instalador del sistema con el APK del launcher (via FileProvider). */
    private fun installAppUpdate() {
        try {
            val name = getSharedPreferences("app", Context.MODE_PRIVATE)
                .getString("app_apk", "") ?: ""
            val dir = getExternalFilesDir("updates")
            var apk: File? = if (dir == null) null else File(dir, name)
            if (!isValidUpdateApk(apk)) {
                // Busca el APK mas reciente si la preferencia se perdio o el
                // nombre no coincide (p. ej. tras restaurar la app).
                apk = latestUpdateApk(dir)
            }
            if (!isValidUpdateApk(apk)) {
                snack(T("No hay un APK descargado; pulsa actualizar",
                    "No downloaded APK; tap update first"))
                return
            }
            getSharedPreferences("app", Context.MODE_PRIVATE).edit()
                .putString("app_apk", apk!!.name).apply()
            val uri = FileProvider.getUriForFile(
                this, packageName + ".fileprovider", apk)
            val input = Intent(Intent.ACTION_VIEW)
            input.setDataAndType(uri, "application/vnd.android.package-archive")
            input.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            startActivity(input)
            log("Instalador abierto: confirma Instalar.")
            snack(T("Confirma la instalación", "Confirm the install"))
        } catch (e: Exception) {
            log("No se pudo abrir el instalador: " + e.message)
            snack(T("Fallo el instalador, mira el registro", "Installer failed, check the log"))
        }
    }

    private fun latestUpdateApk(dir: File?): File? {
        if (dir == null || !dir.isDirectory) return null
        val files = dir.listFiles { d, n -> n.startsWith("launcher-") && n.endsWith(".apk") }
            ?: return null
        var best: File? = null
        for (f in files) {
            if (best == null || f.lastModified() > best.lastModified()) best = f
        }
        return best
    }

    /** Linea Next: el agente va embebido y la app es solo el chat (sin panel). */
    private fun chatOnly(): Boolean {
        return LocalRuntime.available(this)
    }

    private fun setFullscreen(full: Boolean) {
        // Con el frontend Compose embebido no hay pantalla completa: se dejan
        // las barras del sistema visibles (la UI ya respeta sus insets).
        if (mobileUiShown) {
            fullscreen = false
            exitImmersive()
            return
        }
        fullscreen = full
        val vis = if (full) View.GONE else View.VISIBLE
        findViewById<View>(R.id.appBar).visibility = vis
        findViewById<View>(R.id.toolbar).visibility = vis
        findViewById<View>(R.id.cardStatus).visibility = vis
        refreshActionButtons()
        findViewById<View>(R.id.boxAdvanced).visibility =
            if (full) View.GONE else (if (advancedOpen) View.VISIBLE else View.GONE)
        val logCard = findViewById<View>(R.id.cardLog)
        logCard?.visibility = vis
        fabControls.visibility = if (full && splashDone) View.VISIBLE else View.GONE
        if (full && splashDone) fabControls.post { restoreFabPos() }
        // Chat-first radical: la web solo existe a pantalla completa; en el
        // panel no hay vista previa.
        cardWeb.visibility = if (full) View.VISIBLE else View.GONE
        applyChatChrome(full)
        if (full) {
            web.onResume()
            web.resumeTimers()
            restoreFabPos()
            if (web.url != null) {
                injectEdgeCss()
                scheduleFootbar()
            }
            // En el arranque el splash sigue visible: no se tapa con el aviso.
            if (splashDone) {
                snack(T("Pantalla completa: el boton abre el menu",
                    "Fullscreen: the button opens the menu"))
            }
        }
    }

    /** En chat la web llena todo (sin tarjeta/margenes) + barras ocultas. En panel se restaura. */
    private fun applyChatChrome(full: Boolean) {
        // La tarjeta del visor siempre sin stroke (el tema le pone un outline
        // de 1dp que se veia como marco). Radio 12dp en panel, plano en chat.
        cardWeb.setRadius(if (full) 0f else dp(12).toFloat())
        cardWeb.cardElevation = 0f
        cardWeb.strokeWidth = 0
        val lp = cardWeb.layoutParams as ViewGroup.MarginLayoutParams
        lp.topMargin = if (full) 0 else dp(16)
        lp.leftMargin = 0
        lp.rightMargin = 0
        lp.bottomMargin = 0
        cardWeb.layoutParams = lp
        val p = if (full) 0 else dp(16)
        boxContent.setPadding(p, p, p, p)
        // Siempre inmersivo (panel y chat): entrar/salir del chat no debe
        // redimensionar la ventana nunca. Barra de estado con swipe.
        enterImmersive()
    }

    /** La pagina de opencode trae su propio marco (margen/borde). Lo aplanamos con CSS. */
    private val EDGE_CSS =
        "html,body{margin:0!important;padding:0!important;max-width:none!important;}" +
            "#root{padding:0!important;}" +
            "*::-webkit-scrollbar{display:none!important;}" +
            "@media (max-width:600px){" +
            ".settings-v2{flex-direction:row!important;}" +
            ".settings-v2>div:first-child{width:38%!important;max-width:180px!important;" +
            "min-width:0!important;flex-shrink:0!important;}" +
            ".settings-v2-panel{flex:1 1 auto!important;min-width:0!important;}" +
            ".settings-v2-tab-header{padding:16px 12px 8px!important;}" +
            ".settings-v2-tab-body{padding:0 12px 12px!important;}" +
            "}"

    private fun injectEdgeCss() {
        try {
            web.evaluateJavascript(
                "(function(){var s=document.getElementById('oc-edge');" +
                    "if(!s){s=document.createElement('style');s.id='oc-edge';" +
                    "s.textContent=" + JSONObject.quote(EDGE_CSS) + ";" +
                    "document.documentElement.appendChild(s);}return 1;})()",
                null)
        } catch (e: Exception) {
            Log.d("OpenCode", "edge-css fallo: " + e.message)
        }
    }

    /** Censo (solo lectura) de elementos pegados al borde izq/sup: el filete en L. */
    private fun censusPageEdges() {
        try {
            web.evaluateJavascript(
                "(function(){try{var out=[];" +
                    "Array.prototype.forEach.call(document.querySelectorAll('*'),function(e){" +
                    "var r=e.getBoundingClientRect();" +
                    "var leftEdge=(r.left<=3&&r.height>300);" +
                    "var topEdge=(r.top<=3&&r.width>300);" +
                    "if(!(leftEdge||topEdge))return;" +
                    "var cs=getComputedStyle(e);" +
                    "out.push((leftEdge?'L':'')+(topEdge?'T':'')+' '+e.tagName.'.'" +
                    "+String(e.className).split(' ').slice(0,3).join('.')" +
                    "+' @'+Math.round(r.left)+','+Math.round(r.top)+' '+Math.round(r.width)+'x'+Math.round(r.height)" +
                    "+' blw='+cs.borderLeftWidth+' btw='+cs.borderTopWidth+' bs='+cs.borderStyle+' bg='+cs.backgroundColor" +
                    "+' sh='+cs.boxShadow);});" +
                    "return out.join(' ~ ');}catch(err){return 'ERR';}})()"
            ) { v -> Log.d("OpenCode", "edge-census: " + v) }
            // Censo 2: barras angostas (<=12px) altas o anchas con su color de fondo.
            web.evaluateJavascript(
                "(function(){try{var out=[];" +
                    "Array.prototype.forEach.call(document.querySelectorAll('*'),function(e){" +
                    "if(out.length>=10)return;" +
                    "var r=e.getBoundingClientRect();" +
                    "var vbar=(r.width<=12&&r.width>0&&r.height>200);" +
                    "var hbar=(r.height<=12&&r.height>0&&r.width>200);" +
                    "if(!(vbar||hbar))return;" +
                    "var cs=getComputedStyle(e);" +
                    "out.push((vbar?'V':'')+(hbar?'H':'')+' '+e.tagName.'.'" +
                    "+String(e.className).split(' ').slice(0,3).join('.')" +
                    "+' @'+Math.round(r.left)+','+Math.round(r.top)+' '+Math.round(r.width)+'x'+Math.round(r.height)" +
                    "+' bg='+cs.backgroundColor+' b='+cs.borderLeftWidth+'/'+cs.borderTopWidth" +
                    "+' flt='+cs.filter);});}catch(err){return 'BERR:'+err;}})()"
            ) { v -> Log.d("OpenCode", "edge-bars: " + v) }
            web.evaluateJavascript(
                "(function(){try{var out=[];" +
                    "Array.prototype.forEach.call(document.querySelectorAll('*'),function(e){" +
                    "if(out.length>=10)return;" +
                    "var ps=['::before','::after'];" +
                    "for(var k=0;k<2;k++){var cs=getComputedStyle(e,ps[k]);" +
                    "if(cs.content==='none'||!cs.content)continue;" +
                    "var bg=cs.backgroundColor;" +
                    "if(bg==='rgba(0, 0, 0, 0)'||bg==='transparent')continue;" +
                    "out.push(ps[k]+' '+e.tagName+'.'+String(e.className).split(' ').slice(0,2).join('.')" +
                    "+' pos='+cs.position+' w='+cs.width+' h='+cs.height+' bg='+bg);}});" +
                    "return out.join(' ~ ');}catch(err){return 'PERR:'+err;}})()"
            ) { v -> Log.d("OpenCode", "edge-pseudo: " + v) }
        } catch (e: Exception) {
            Log.d("OpenCode", "edge-census fallo: " + e.message)
        }
    }

    private fun dumpPageShell() {
        try {
            web.evaluateJavascript(
                "(function(){function s(e){if(!e)return null;var c=getComputedStyle(e);" +
                    "return {t:e.tagName,i:e.id||'',c:(e.className&&e.className.baseVal!==undefined" +
                    "?e.className.baseVal:e.className)||'',m:c.margin,p:c.padding," +
                    "b:(c.borderWidth+' '+c.borderStyle),r:c.borderRadius," +
                    "sh:c.boxShadow,o:c.outlineStyle};}" +
                    "var k=[s(document.body)];" +
                    "var r=(document.getElementById('root')||document.body).firstElementChild;var n=0;" +
                    "while(r&&n<6){k.push(s(r));r=r.firstElementChild;n++;}" +
                    "return JSON.stringify(k).slice(0,3000);})()"
            ) { v -> Log.d("OpenCode", "DOM-shell: " + v) }
        } catch (e: Exception) {
            Log.d("OpenCode", "dom-dump fallo: " + e.message)
        }
    }

    /**
     * Una sola pasada: aplana bordes/sombras/fondos-con-imagen de contenedores
     * grandes (el filete claro de los paneles). Sin observador ni repeticiones.
     */
    private fun flattenViewportFrame() {
        try {
            web.evaluateJavascript(
                "(function(){try{" +
                    "var vw=window.innerWidth,vh=window.innerHeight;" +
                    // Solo la carcasa (hasta 5 niveles): recorrer todo el DOM
                    // y escribir estilos intercalados fuerza reflujo por nodo.
                    "var root=document.getElementById('root')||document.body;" +
                    "var list=[document.body,root],level=[root];" +
                    "for(var d=0;d<5&&list.length<400;d++){var next=[];" +
                    "for(var i=0;i<level.length&&list.length<400;i++){" +
                    "var kids=level[i].children;" +
                    "for(var j=0;j<kids.length&&list.length<400;j++){" +
                    "next.push(kids[j]);list.push(kids[j]);}}" +
                    "level=next;if(!level.length)break;}" +
                    "var todo=[];" +
                    "for(var i=0;i<list.length;i++){var e=list[i],r=e.getBoundingClientRect();" +
                    "var full=(r.width>=vw-8&&r.height>=vh-8&&r.left<=8&&r.top<=8);" +
                    "var big=(r.width>=vw*0.8&&r.height>=vh*0.4);" +
                    "if(!(full||big))continue;" +
                    "var cs=getComputedStyle(e);" +
                    "var bs=((cs.borderWidth!=='0px'&&cs.borderStyle!=='none')" +
                    "||cs.boxShadow!=='none'||cs.outlineStyle!=='none');" +
                    "var fl=cs.filter||'';" +
                    "var fi=(fl&&fl!=='none'&&fl.indexOf('drop-shadow')>=0);" +
                    "var bi=cs.backgroundImage||'';" +
                    "var im=(bi&&bi!=='none');" +
                    "if(bs||fi||im)todo.push([e,bs,fi,im,r.width,r.height]);}" +
                    // Lecturas terminadas: ahora se aplican los cambios de golpe.
                    "for(var k=0;k<todo.length;k++){var e=todo[k][0];" +
                    "if(todo[k][1]){e.style.setProperty('border','0','important');" +
                    "e.style.setProperty('box-shadow','none','important');" +
                    "e.style.setProperty('outline','none','important');}" +
                    "if(todo[k][2]){e.style.setProperty('filter','none','important');" +
                    "e.style.setProperty('-webkit-filter','none','important');}" +
                    "if(todo[k][3])e.style.setProperty('background-image','none','important');}" +
                    "return todo.length+'|';}catch(err){return -1;}})()"
            ) { v ->
                if (v != null && v != "\"0|\"") Log.d("OpenCode", "edge-fix: " + v)
            }
        } catch (e: Exception) {
            Log.d("OpenCode", "edge-fix fallo: " + e.message)
        }
    }

    /** La UI web dice "Desktop" (sección y pie "OpenCode Desktop"): en el
     *  móvil debe decir "Mobile". Solo texto exacto o el nombre compuesto. */
    private fun rebrandDesktopToMobile() {
        try {
            web.evaluateJavascript(
                "(function(){try{" +
                    // TreeWalker de textos: no concatena subarboles ni recorre
                    // elementos, y el observador se agrupa para no repetirlo
                    // en cada mutacion del streaming.
                    "function fix(){var n=0,w=document.createTreeWalker(" +
                    "document.body,NodeFilter.SHOW_TEXT,null),t;" +
                    "while(t=w.nextNode()){var v=t.nodeValue;if(!v)continue;" +
                    "if(v.indexOf('OpenCode Desktop')>=0){" +
                    "t.nodeValue=v.split('OpenCode Desktop').join('OpenCode Mobile');n++;}" +
                    "else if(v.trim()==='Desktop'){t.nodeValue='Mobile';n++;}}" +
                    "return n;}" +
                    "var n=fix();" +
                    "if(!window.__ocBrandObs&&window.MutationObserver){" +
                    "window.__ocBrandObs=new MutationObserver(function(){" +
                    "if(window.__ocBrandT)return;" +
                    "window.__ocBrandT=setTimeout(function(){" +
                    "window.__ocBrandT=null;fix();},350);});" +
                    "window.__ocBrandObs.observe(document.body,{childList:true,subtree:true});}" +
                    "return 'brand:'+n;}catch(err){return 'brand-ERR:'+err;}})()"
            ) { v -> Log.d("OpenCode", "brand-fix: " + v) }
        } catch (e: Exception) {
            Log.d("OpenCode", "brand-fix fallo: " + e.message)
        }
    }

    /** El switch "Auto-accept permissions" de opencode nace deshabilitado fuera
     *  de una sesion (su logica exige ?dir= en la ruta). Lo sustituimos por uno
     *  propio que manda al interruptor global del launcher. */
    private fun shimAutoAccept() {
        try {
            web.evaluateJavascript(
                "(function(){try{" +
                    "if(window.__ocAutoAcceptShim)return 'ya';" +
                    "window.__ocAutoAcceptShim=true;" +
                    "function on(){try{return String(ocConfig.autoAccept())==='1';}catch(e){return false;}}" +
                    "function paint(sw,v){if(!sw)return;" +
                    "if(v)sw.setAttribute('data-checked','');else sw.removeAttribute('data-checked');}" +
                    "function apply(){" +
                    "var row=document.querySelector('[data-action=settings-auto-accept-permissions]');" +
                    "if(!row)return 0;" +
                    "var old=row.querySelector('.oc-auto-shim');if(old)old.remove();" +
                    "var sw=row.querySelector('[data-component=switch]');" +
                    "if(!sw)return 0;" +
                    "sw.style.display='';" +
                    "sw.removeAttribute('data-disabled');" +
                    "sw.removeAttribute('data-readonly');" +
                    "sw.removeAttribute('aria-disabled');" +
                    "sw.style.cursor='pointer';" +
                    "paint(sw,on());" +
                    "return 1;}" +
                    "document.addEventListener('pointerdown',function(ev){" +
                    "var row=document.querySelector('[data-action=settings-auto-accept-permissions]');" +
                    "if(!row)return;" +
                    "var sw=row.querySelector('[data-component=switch]');" +
                    "var r=row.getBoundingClientRect();var x=ev.clientX,y=ev.clientY;" +
                    "var sr=sw?sw.getBoundingClientRect():null;" +
                    "var inSw=!!(sw&&(sw.contains(ev.target)||(sr&&x>=sr.left-12&&x<=sr.right+12&&y>=sr.top-12&&y<=sr.bottom+12)));" +
                    "if(!inSw&&(x<r.left-6||x>r.right+6||y<r.top-6||y>r.bottom+6))return;" +
                    "try{ocConfig.debug('toggle tap '+x.toFixed(0)+','+y.toFixed(0));}catch(e){}" +
                    "ev.preventDefault();ev.stopPropagation();" +
                    "var was=on();paint(sw,!was);" +
                    "try{ocConfig.toggleAutoAccept();}catch(e){paint(sw,was);}" +
                    "},true);" +
                    "var t=null;" +
                    "if(window.MutationObserver)new MutationObserver(function(){" +
                    "if(t)return;t=setTimeout(function(){t=null;apply();},250);})" +
                    ".observe(document.body,{childList:true,subtree:true});" +
                    "apply();setTimeout(apply,400);return 'auto-shim';}catch(e){return 'ERR:'+e;}})()"
            ) { v -> Log.d("OpenCode", "auto-shim: " + v) }
        } catch (e: Exception) {
            Log.d("OpenCode", "auto-shim fallo: " + e.message)
        }
    }

    private fun hideShortcutsSettings() {
        try {
            web.evaluateJavascript(
                "(function(){try{" +
                    "if(window.__ocHideShortcuts)return 'ya';" +
                    "window.__ocHideShortcuts=true;" +
                    // Solo actua si hay ajustes/dialogo abierto: en el chat no
                    // cuesta nada y ya no queda un interval de 600 ms eterno.
                    "function hide(){" +
                    "var root=document.querySelector('[data-variant=settings]')" +
                    "||document.querySelector('[role=dialog]');" +
                    "if(!root)return 0;" +
                    "var n=0;" +
                    "var ws=root.querySelectorAll('[data-slot=tabs-v2-trigger-wrapper][data-value=shortcuts]');" +
                    "for(var i=0;i<ws.length;i++){" +
                    "ws[i].style.display='none';ws[i].setAttribute('aria-hidden','true');n++;}" +
                    "var cs=root.querySelectorAll('[data-slot=tabs-v2-content]');" +
                    "for(var j=0;j<cs.length;j++){var h=cs[j].querySelector('h2');" +
                    "var x=(h?h.textContent:cs[j].textContent)||'';" +
                    "if(/keyboard shortcuts|atajos de teclado/i.test(x)){" +
                    "cs[j].style.display='none';n++;}}" +
                    "if(n===0){var tn=root.getElementsByTagName('*');" +
                    "for(var m=0;m<tn.length;m++){var el=tn[m];" +
                    "if(el.children.length===0){var tx=(el.textContent||'').trim();" +
                    "if(tx==='Shortcuts'||tx==='Atajos'||tx==='Atajos de teclado'){" +
                    "var w=el.closest('[data-slot=tabs-v2-trigger-wrapper]')||el.closest('[data-value]');" +
                    "if(w){w.style.display='none';w.setAttribute('aria-hidden','true');n++;}}}}}" +
                    "return n;}" +
                    "function schedule(){if(window.__ocHideT)return;" +
                    "window.__ocHideT=setTimeout(function(){" +
                    "window.__ocHideT=null;hide();},300);}" +
                    "if(window.MutationObserver)new MutationObserver(schedule)" +
                    ".observe(document.body,{childList:true,subtree:true});" +
                    "var r=hide();setTimeout(hide,700);setTimeout(hide,2200);" +
                    "return 'shortcuts:'+r;}catch(e){return 'ERR:'+e;}})()"
            ) { v -> Log.d("OpenCode", "shortcuts-hide: " + v) }
        } catch (e: Exception) {
            Log.d("OpenCode", "shortcuts-hide fallo: " + e.message)
        }
    }

    /** En movil el tooltip de "context usage" no abre al tocar (Kobalte ignora
     *  touch y el click abre el panel Context, que no existe por debajo de 768px).
     *  Emulamos el hover de PC: pointerenter sintetico y bloqueo del click. */
    private fun shimUsageTap() {
        try {
            web.evaluateJavascript(
                "(function(){try{" +
                    "if(window.__ocUsageTap)return 'ya';" +
                    "window.__ocUsageTap=true;" +
                    "function find(el){" +
                    "var tr=el&&el.closest?el.closest('[data-component=tooltip-v2-trigger]'):null;" +
                    "if(!tr)return null;" +
                    "if(!tr.querySelector('[data-component=progress-circle-v2],[data-component=progress-circle]'))return null;" +
                    "return tr;}" +
                    "function leave(tr){try{tr.dispatchEvent(new PointerEvent('pointerleave',{bubbles:false,cancelable:true,pointerType:'mouse',isPrimary:true}));}catch(e){}}" +
                    "document.addEventListener('pointerdown',function(ev){" +
                    "var tr=find(ev.target);" +
                    "if(tr){ev.preventDefault();ev.stopPropagation();" +
                    "if(window.__ocUsageOpen===tr)return;" +
                    "window.__ocUsageOpen=tr;" +
                    "setTimeout(function(){try{tr.dispatchEvent(new PointerEvent('pointerenter',{bubbles:false,cancelable:true,pointerType:'mouse',isPrimary:true}));}catch(e){}},30);" +
                    "return;}" +
                    "if(window.__ocUsageOpen){leave(window.__ocUsageOpen);window.__ocUsageOpen=null;}" +
                    "},true);" +
                    "document.addEventListener('click',function(ev){" +
                    "var tr=find(ev.target);" +
                    "if(tr){ev.preventDefault();ev.stopPropagation();}" +
                    "},true);" +
                    "return 'usage-ok';}catch(e){return 'ERR:'+e;}})()"
            ) { v -> Log.d("OpenCode", "usage-tap: " + v) }
        } catch (e: Exception) {
            Log.d("OpenCode", "usage-tap fallo: " + e.message)
        }
    }

    /** El Help de la web apunta al Discord de opencode (upstream): lo redirigimos
     *  a los issues del launcher. Observador + click delegado porque la SPA
     *  renderiza tarde y puede usar window.open en vez de href. */
    private fun redirectHelpToIssues() {
        try {
            val dest = "https://github.com/" + REPORT_REPO + "/issues"
            web.evaluateJavascript(
                "(function(){try{" +
                    "var DEST='" + dest + "';" +
                    "function fix(){var n=0;" +
                    "Array.prototype.forEach.call(document.querySelectorAll('a[href*=\"discord\"],a[href*=\"feedback\"]')," +
                    "function(a){if(a.__ocf)return;a.__ocf=1;a.setAttribute('href',DEST);n++;});" +
                    "return n;}" +
                    "var c=fix();" +
                    "if(!window.__ocHelpObs&&window.MutationObserver){" +
                    "window.__ocHelpObs=new MutationObserver(function(){" +
                    "if(window.__ocHelpT)return;" +
                    "window.__ocHelpT=setTimeout(function(){" +
                    "window.__ocHelpT=null;fix();},250);});" +
                    "window.__ocHelpObs.observe(document.documentElement," +
                    "{childList:true,subtree:true,attributes:true,attributeFilter:['href']});}" +
                    "if(window.__ocHelpClk)document.removeEventListener('click',window.__ocHelpClk,true);" +
                    "window.__ocHelpClk=function(e){var t=(e.target&&e.target.closest)" +
                    "?e.target.closest('a[href*=\"discord\"],a[href*=\"feedback\"]'):null;" +
                    "if(t){e.preventDefault();e.stopPropagation();window.location.href=DEST;}};" +
                    "document.addEventListener('click',window.__ocHelpClk,true);" +
                    "return 'helpfix:'+c;}catch(err){return 'helpfix-ERR:'+err;}})()"
            ) { v -> Log.d("OpenCode", "help-fix: " + v) }
        } catch (e: Exception) {
            Log.d("OpenCode", "help-fix fallo: " + e.message)
        }
    }

    private fun dp(v: Int): Int {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(),
            resources.displayMetrics).toInt()
    }

    private fun enterImmersive() {
        try {
            // Sin esto, Android pinta de negro la zona del agujero de la camara
            // aunque la barra de estado este oculta (letterbox del cutout).
            if (Build.VERSION.SDK_INT >= 28) {
                val lp = window.attributes
                lp.layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams
                    .LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                window.attributes = lp
            }
            WindowCompat.setDecorFitsSystemWindows(window, false)
            val c = WindowCompat.getInsetsController(window, window.decorView)
            if (c != null) {
                c.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                c.hide(WindowInsetsCompat.Type.systemBars())
            }
        } catch (ignored: Exception) {
        }
    }

    private fun exitImmersive() {
        try {
            WindowCompat.setDecorFitsSystemWindows(window, true)
            val c = WindowCompat.getInsetsController(window, window.decorView)
            c?.show(WindowInsetsCompat.Type.systemBars())
        } catch (ignored: Exception) {
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (mobileUiShown) return
        if (hasFocus && fullscreen) {
            web.resumeTimers()
            enterImmersive()
        }
    }

    private fun hasAllFilesAccess(): Boolean {
        // Ya no se usa "todos los archivos": el workspace es privado y los
        // proyectos externos se importan con el selector del sistema.
        return true
    }

    /** Acceso amplio a /sdcard: "todos los archivos" en Android 11+, o el
     *  permiso legacy en Android 8-10. */
    private fun hasShareStorage(): Boolean {
        if (Build.VERSION.SDK_INT >= 30) return hasAllFilesAccess()
        return ContextCompat.checkSelfPermission(this,
            Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
    }

    /** Descargas publicas si se pueden escribir; si no, la carpeta externa
     *  privada de la app (el agente corre con el mismo UID y la lee igual). */
    private fun shareDir(): File {
        // Sin MANAGE_EXTERNAL_STORAGE: solo la carpeta externa privada de la
        // app (Android/data/<pkg>/files), accesible sin permisos.
        var base = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
        if (base == null) base = filesDir
        return File(base, "opencode-shares")
    }

    private fun shareLocationLabel(): String {
        val downloads = Environment.getExternalStoragePublicDirectory(
            Environment.DIRECTORY_DOWNLOADS)
        if (shareDir().absolutePath.startsWith(downloads.absolutePath)) {
            return T("Los archivos se copian a Descargas/opencode-shares",
                "Files are copied to Downloads/opencode-shares")
        }
        return T("Los archivos se copian a la carpeta privada de la app (Android/data)",
            "Files are copied to the app's private folder (Android/data)")
    }

    private fun progressFile(): File {
        return File(filesDir, "update.progress")
    }

    /** Lee "NN:texto" del marcador que escribe Termux en /sdcard. Devuelve null si no hay nada. */
    private fun readProgressStage(): IntArray? {
        try {
            BufferedReader(FileReader(progressFile())).use { r ->
                val line = r.readLine() ?: return null
                val i = line.indexOf(':')
                if (i <= 0) return null
                return intArrayOf(line.substring(0, i).trim().toInt(), 0)
            }
        } catch (e: Exception) {
            return null
        }
    }

    private fun readProgressText(): String {
        try {
            BufferedReader(FileReader(progressFile())).use { r ->
                val line = r.readLine() ?: return ""
                val i = line.indexOf(':')
                return if (i < 0) line else line.substring(i + 1).trim()
            }
        } catch (e: Exception) {
            return ""
        }
    }

    private fun startProgressPoll() {
        stopProgressPoll()
        updating = true // stop lo apaga; el poll nuevo necesita bandera activa
        progressTick = object : Runnable {
            override fun run() {
                if (!updating) return
                val elapsed = System.currentTimeMillis() - updateStart
                if (elapsed > 30 * 60 * 1000) {
                    updating = false
                    progress.isIndeterminate = true
                    progress.visibility = View.GONE
                    log("Progreso: timeout 30min, revisa Termux manual.")
                    snack(T("Timeout de progreso", "Progress timeout"))
                    return
                }
                val st = readProgressStage()
                if (st != null) {
                    val stage = st[0]
                    val text = readProgressText()
                    // Descarga con MB leidos/total: la barra es la fraccion
                    // real de descarga (no se queda clavada en la fase 45).
                    val mbm = java.util.regex.Pattern.compile("(\\d+)\\s*M\\s*/\\s*(\\d+)\\s*M").matcher(text)
                    if (mbm.find()) {
                        try {
                            val down = mbm.group(1).toLong()
                            val tot = mbm.group(2).toLong()
                            if (tot > 0) {
                                val pct = Math.min(100, Math.max(0, down * 100 / tot)).toInt()
                                if (pct / 10 != lastMbQ) {
                                    lastMbQ = pct / 10
                                    log("Progreso descarga " + down + "/" + tot + " MB (" + pct + "%)")
                                }
                                lastStage = stage
                                progress.isIndeterminate = false
                                progress.visibility = View.VISIBLE
                                progress.setProgressCompat(pct, true)
                                val s2 = elapsed / 1000
                                txtStatus.setText(T("Descargando: ", "Downloading: ") + down + "/" + tot + " MB (" + pct + "%) · " +
                                    String.format("%02d:%02d", s2 / 60, s2 % 60))
                                progressHandler.postDelayed(this, 3000)
                                return
                            }
                        } catch (ignored: Exception) {
                        }
                    }
                    if (stage >= 100) {
                        // Solo vale un 100 posterior al toque: un 100 viejo es
                        // de un run anterior (no disparar finish fantasma).
                        var mm = 0L
                        try {
                            mm = progressFile().lastModified()
                        } catch (ignored: Exception) {
                        }
                        if (mm > updateStart) {
                            // EXIT real del instalador: solo el 0 es exito verificado.
                            var ec = -1
                            try {
                                val em = java.util.regex.Pattern.compile("EXIT:(\\d+)").matcher(text)
                                if (em.find()) ec = em.group(1).toInt()
                            } catch (ignored: Exception) {
                            }
                            if (ec == 0) {
                                // Exito: la instalada ya es la ultima -> ocultar el
                                // boton YA (el re-chequeo posterior lo confirma por version).
                                updInstalled = updLatest
                                updatePending = false
                                getSharedPreferences("app", Context.MODE_PRIVATE).edit()
                                    .putString("upd_installed", updInstalled)
                                    .putBoolean("upd_pending", false).apply()
                                refreshUpdateBtn()
                                log("Actualizacion instalada: reinicio el servidor para aplicarla.")
                                snack(T("Actualización terminada, reiniciando…",
                                    "Update finished, restarting…"))
                                finishUpdateFlow()
                            } else {
                                // Fallo (o sin codigo): no reiniciar a ciegas con un
                                // binario a medias; el boton sigue y se puede reintentar.
                                log("Update termino con EXIT:" + ec + ": no reinicio, revisa Termux y vuelve a pulsar Actualizar.")
                                snack(T("Terminó con errores (EXIT:" + ec + "), no se reinicia: reintenta",
                                    "Finished with errors (EXIT:" + ec + "), not restarting: retry"))
                                updating = false
                                progress.isIndeterminate = true
                                progress.visibility = View.GONE
                                getSharedPreferences("app", Context.MODE_PRIVATE).edit()
                                    .putLong("upd_ts", 0).apply()
                            }
                            return
                        }
                    }
                    if (stage != lastStage) {
                        lastStage = stage
                        log("Progreso " + stage + "%: " + text)
                    }
                    if (stage < 100) {
                        progress.isIndeterminate = false
                        progress.visibility = View.VISIBLE
                        progress.setProgressCompat(Math.min(100, Math.max(0, stage)), true)
                        val s = elapsed / 1000
                        txtStatus.setText(T("Actualizando: ", "Updating: ") + stage + "% " + text +
                            " · " + String.format("%02d:%02d", s / 60, s % 60))
                    } else {
                        // 100 anterior al toque: tratar como espera (el run
                        // nuevo aun no escribe su fin).
                        progress.isIndeterminate = true
                        progress.visibility = View.VISIBLE
                        val s = elapsed / 1000
                        txtStatus.setText(T("Actualizando opencode… ", "Updating opencode… ") +
                            String.format("%02d:%02d", s / 60, s % 60))
                    }
                } else {
                    val s = elapsed / 1000
                    // Sin marcador (script arrancando o sin permiso de archivos):
                    // spinner + tiempo siempre visibles; % cuando haya lectura.
                    progress.isIndeterminate = true
                    progress.visibility = View.VISIBLE
                    txtStatus.setText(T("Actualizando opencode… ", "Updating opencode… ") +
                        String.format("%02d:%02d", s / 60, s % 60))
                    // Sin marcador 16 min ≈ instalador agotado (timeout 900):
                    // cerrar por verdad de version (reinicia y reevalua).
                    if (elapsed > 16 * 60 * 1000) {
                        log("Actualizacion sin marcador 16min: reinicio y reevaluo por version.")
                        snack(T("Revisando version instalada…", "Checking installed version…"))
                        finishUpdateFlow()
                        return
                    }
                }
                progressHandler.postDelayed(this, 3000)
            }
        }
        progressHandler.post(progressTick!!)
    }

    private fun stopProgressPoll() {
        updating = false
        val tick = progressTick
        if (tick != null) progressHandler.removeCallbacks(tick)
    }

    /** Cierre comun del update: para el poll, invalida cache y reinicia el
     *  servidor; el re-chequeo posterior decide por version real. */
    private fun finishUpdateFlow() {
        updating = false
        progress.isIndeterminate = true
        progress.visibility = View.GONE
        getSharedPreferences("app", Context.MODE_PRIVATE).edit()
            .putLong("upd_ts", 0).apply()
        restartServer()
    }

    override fun onDestroy() {
        stopProgressPoll()
        super.onDestroy()
    }

    private fun setBusy(busy: Boolean) {
        progress.visibility = if (busy) View.VISIBLE else View.GONE
    }

    private fun snack(m: String) {
        if (splash != null && splash?.visibility == View.VISIBLE) {
            pendingSplashSnack = m
            return
        }
        Snackbar.make(web, m, Snackbar.LENGTH_SHORT).show()
    }

    private fun log(m: String) {
        txtLog.append("\n" + m + "\n")
        AppLog.line("app", m)
    }

    private fun isPortOpen(): Boolean {
        return try {
            Socket().use { sock ->
                sock.connect(InetSocketAddress(HOST, PORT), 1500)
                true
            }
        } catch (e: Exception) {
            false
        }
    }
}
