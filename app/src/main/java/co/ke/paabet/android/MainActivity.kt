package co.ke.paabet.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import co.ke.paabet.android.data.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay

private val Forest = Color(0xFF08110D)
private val Panel = Color(0xFF14231B)
private val Lime = Color(0xFFB7F36B)
private val Muted = Color(0xFF9AA99E)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val client = ApiFactory.create(this)
        setContent { PaabetApp(client) }
    }
}

@Composable
fun PaabetApp(client: ApiClient) {
    val api = client.api
    var tab by remember { mutableStateOf("Game") }
    var user by remember { mutableStateOf<UserDto?>(null) }
    var game by remember { mutableStateOf<GameStateDto?>(null) }
    var wallet by remember { mutableStateOf<ApiResponse?>(null) }
    var config by remember { mutableStateOf<ApiResponse?>(null) }
    var serverOffsetMs by remember { mutableLongStateOf(0L) }
    var betList by remember { mutableStateOf<List<BetDto>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var authOpen by remember { mutableStateOf(false) }
    var otpOpen by remember { mutableStateOf(false) }
    var otpPhone by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val snack = remember { SnackbarHostState() }

    suspend fun reload() {
        val me = api.me()
        client.csrf.token = me.csrf
        user = me.user
        val stateResponse = api.state()
        game = GameStateDto(now_ms = stateResponse.now_ms, round = stateResponse.round, history = stateResponse.history, bets = stateResponse.bets ?: emptyList(), me = stateResponse.me)
        if (user != null) {
            wallet = api.wallet()
            betList = api.bets().bets ?: emptyList()
        } else {
            wallet = null
            betList = emptyList()
        }
    }
    LaunchedEffect(Unit) {
        runCatching { config = api.config(); reload() }.onFailure { snack.showSnackbar(it.message ?: "Connection failed") }
    }

    LaunchedEffect(user?.id) {
        while (true) {
            val t0 = System.currentTimeMillis()
            try {
                val response = api.state()
                val t1 = System.currentTimeMillis()
                serverOffsetMs = (response.now_ms ?: t1) - ((t0 + t1) / 2)
                game = GameStateDto(now_ms = response.now_ms, round = response.round, history = response.history, bets = response.bets ?: emptyList(), me = response.me)
                val startAt = response.round?.starts_at_ms ?: Long.MAX_VALUE
                delay(if (System.currentTimeMillis() + serverOffsetMs >= startAt) 250L else 900L)
            } catch (_: Exception) { delay(2000L) }
        }
    }

    MaterialTheme(colorScheme = darkColorScheme(primary = Lime, background = Forest,
        surface = Panel, onPrimary = Forest, onBackground = Color.White, onSurface = Color.White)) {
        Scaffold(containerColor = Forest, snackbarHost = { SnackbarHost(snack) },
            bottomBar = {
                NavigationBar(containerColor = Panel) {
                    listOf("Game", "Wallet", "History", "Account").forEach { item ->
                        NavigationBarItem(selected = tab == item, onClick = { tab = item },
                            icon = { Icon(when (item) {
                                "Game" -> Icons.Default.Casino
                                "Wallet" -> Icons.Default.AccountBalanceWallet
                                "History" -> Icons.Default.History
                                else -> Icons.Default.Person
                            }, contentDescription = item) },
                            label = { Text(item) },
                            colors = NavigationBarItemDefaults.colors(selectedIconColor = Lime,
                                selectedTextColor = Lime, indicatorColor = Forest, unselectedTextColor = Muted))
                    }
                }
            }) { inset ->
            Column(Modifier.fillMaxSize().padding(inset).padding(horizontal = 18.dp)) {
                Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(R.drawable.paabet_logo),
                        contentDescription = "PAABET brand logo",
                        modifier = Modifier.size(64.dp),
                        contentScale = ContentScale.Fit
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("PLAY RESPONSIBLY", color = Muted, fontSize = 10.sp, letterSpacing = 2.sp)
                    }
                    TextButton(onClick = { authOpen = true }) { Text(if (user == null) "Sign in" else (user?.name ?: "Account")) }
                }
                when (tab) {
                    "Game" -> GamePage(game, user != null, config, serverOffsetMs,
                        onRefresh = { scope.launch { runCatching { reload() }.onFailure { snack.showSnackbar(it.message ?: "Refresh failed") } } },
                        onLogin = { authOpen = true },
                        onBet = { slot, stake ->
                            scope.launch {
                                runCatching { api.placeBet(BetRequest(slot = slot, amount = stake)) }
                                    .onSuccess { reload(); snack.showSnackbar("Bet request sent") }
                                    .onFailure { snack.showSnackbar(it.message ?: "Bet failed") }
                            }
                        },
                        onCancel = { roundId, slot ->
                            scope.launch {
                                runCatching { api.cancelBet(RoundActionRequest(roundId, slot)) }
                                    .onSuccess { reload(); snack.showSnackbar("Bet cancelled") }
                                    .onFailure { snack.showSnackbar(it.message ?: "Cancel failed") }
                            }
                        },
                        onCashout = { roundId, slot ->
                            scope.launch {
                                runCatching { api.cashout(RoundActionRequest(roundId, slot)) }
                                    .onSuccess { reload(); snack.showSnackbar("Cash-out request processed") }
                                    .onFailure { snack.showSnackbar(it.message ?: "Cash-out failed") }
                            }
                        })
                    "Wallet" -> WalletPage(user != null, wallet, config, onLogin = { authOpen = true },
                        onDeposit = { v ->
                            scope.launch {
                                runCatching { api.deposit(AmountRequest(v)) }
                                    .onSuccess { snack.showSnackbar(it.message ?: "M-Pesa prompt requested. Check your phone."); reload() }
                                    .onFailure { snack.showSnackbar(it.message ?: "Deposit failed") }
                            }
                        }, onWithdraw = { v ->
                            scope.launch {
                                runCatching { api.withdraw(AmountRequest(v)) }
                                    .onSuccess { snack.showSnackbar(it.message ?: "Withdrawal submitted"); reload() }
                                    .onFailure { snack.showSnackbar(it.message ?: "Withdrawal failed") }
                            }
                        }, onCheckDeposit = { id ->
                            scope.launch {
                                runCatching { api.depositStatus(id) }
                                    .onSuccess { snack.showSnackbar("Deposit status: ${it.status ?: "unknown"}"); reload() }
                                    .onFailure { snack.showSnackbar(it.message ?: "Could not refresh payment") }
                            }
                        })
                    "History" -> HistoryPage(betList)
                    else -> AccountPage(
                        user = user,
                        onSignIn = { authOpen = true },
                        onSignOut = {
                            scope.launch {
                                runCatching { api.logout() }
                                client.csrf.token = null
                                user = null
                                wallet = null
                                game = null
                            }
                        },
                        onSetLimit = { limit ->
                            scope.launch {
                                runCatching { api.setLimits(LimitsRequest(limit)) }
                                    .onSuccess { reload(); snack.showSnackbar(it.message ?: "Limit request submitted") }
                                    .onFailure { snack.showSnackbar(it.message ?: "Could not update limit") }
                            }
                        },
                        onExclude = { days ->
                            scope.launch {
                                runCatching { api.selfExclude(ExcludeRequest(days)) }
                                    .onSuccess {
                                        reload()
                                        snack.showSnackbar(it.message ?: "Self-exclusion processed")
                                    }
                                    .onFailure { snack.showSnackbar(it.message ?: "Could not process self-exclusion") }
                            }
                        }
                    )
                }
            }
        }
        if (authOpen) AuthDialog(onDismiss = { authOpen = false },
            onSubmit = { identifier, password, register, phone, ageConfirmed ->
                scope.launch {
                    busy = true
                    runCatching {
                        if (register) api.register(RegisterRequest(phone, identifier, password, ageConfirmed))
                        else api.login(LoginRequest(identifier, password))
                    }.onSuccess { result ->
                        client.csrf.token = result.csrf
                        if (result.otp_required) {
                            otpPhone = result.phone
                            authOpen = false
                            otpOpen = true
                        } else {
                            user = result.user
                            authOpen = false
                            runCatching { reload() }
                        }
                    }.onFailure { snack.showSnackbar(it.message ?: "Authentication failed") }
                    busy = false
                }
            }, busy = busy)
        if (otpOpen) {
            OtpDialog(
                phone = otpPhone,
                busy = busy,
                onDismiss = { otpOpen = false },
                onResend = {
                    scope.launch {
                        runCatching { api.resendLoginOtp() }
                            .onSuccess { snack.showSnackbar(it.message ?: "A new code was requested") }
                            .onFailure { snack.showSnackbar(it.message ?: "Could not resend code") }
                    }
                },
                onVerify = { code ->
                    scope.launch {
                        busy = true
                        runCatching { api.verifyLoginOtp(OtpRequest(code)) }
                            .onSuccess { result ->
                                client.csrf.token = result.csrf
                                otpOpen = false
                                runCatching { reload() }
                            }
                            .onFailure { snack.showSnackbar(it.message ?: "Code verification failed") }
                        busy = false
                    }
                }
            )
        }
    }
}

@Composable private fun SectionTitle(title: String, subtitle: String) {
    Text(title, fontSize = 24.sp, fontWeight = FontWeight.Bold)
    Text(subtitle, color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 3.dp, bottom = 14.dp))
}

@Composable private fun GamePage(game: GameStateDto?, signedIn: Boolean, config: ApiResponse?, serverOffsetMs: Long, onRefresh: () -> Unit,
                                 onLogin: () -> Unit, onBet: (Int, Int) -> Unit,
                                 onCancel: (Long, Int) -> Unit, onCashout: (Long, Int) -> Unit) {
    var amount by remember { mutableStateOf("10") }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { SectionTitle("Crash game", "Follow live rounds and recent results") }
        item {
            Column(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(20.dp)).padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text("CURRENT MULTIPLIER", color = Muted, fontSize = 11.sp)
                val startAt = game?.round?.starts_at_ms ?: System.currentTimeMillis()
                val elapsed = (System.currentTimeMillis() + serverOffsetMs - startAt).coerceAtLeast(0L)
                val growth = config?.growth_rate ?: 0.0
                val cap = config?.max_multiplier ?: 20.0
                val currentMultiplier = if (System.currentTimeMillis() + serverOffsetMs >= startAt) minOf(cap, kotlin.math.floor(100.0 * kotlin.math.exp(growth * elapsed / 1000.0)) / 100.0) else 1.0
                Text("${"%.2f".format(currentMultiplier)}x",
                    color = Lime, fontSize = 52.sp, fontWeight = FontWeight.Black)
                Text(game?.round?.status?.uppercase() ?: "CONNECTING", color = Muted)
                OutlinedButton(onClick = onRefresh) { Icon(Icons.Default.Refresh, null); Text(" Refresh") }
            }
        }
        item {
            Column(Modifier.background(Panel, RoundedCornerShape(18.dp)).padding(16.dp)) {
                Text("PLACE YOUR BET", fontWeight = FontWeight.Bold)
                OutlinedTextField(amount, { amount = it.filter(Char::isDigit) }, label = { Text("Stake (KES)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                val roundId = game?.round?.id ?: 0L
                val serverNow = System.currentTimeMillis() + serverOffsetMs
                val running = serverNow >= (game?.round?.starts_at_ms ?: Long.MAX_VALUE)
                val myBets = game?.me?.bets.orEmpty().filter { it.round_id == roundId }
                (1..2).forEach { slot ->
                    val activeBet = myBets.firstOrNull { it.slot == slot && it.status == "active" }
                    Button(
                        enabled = !signedIn || (roundId > 0 && (activeBet != null || !running)),
                        onClick = {
                            if (!signedIn) onLogin()
                            else if (activeBet != null && running) onCashout(roundId, slot)
                            else if (activeBet != null) onCancel(roundId, slot)
                            else onBet(slot, amount.toIntOrNull() ?: 0)
                        },
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
                    ) {
                        Text(when {
                            !signedIn -> "Sign in to play · slot $slot"
                            activeBet != null && running -> "Cash out · slot $slot"
                            activeBet != null -> "Cancel bet · slot $slot"
                            else -> "Place bet · slot $slot"
                        })
                    }
                }
                Text("18+ only. Only stake what you can afford to lose.", color = Muted, fontSize = 11.sp)
            }
        }
    }
}

@Composable private fun WalletPage(signedIn: Boolean, wallet: ApiResponse?, config: ApiResponse?, onLogin: () -> Unit,
                                   onDeposit: (Int) -> Unit, onWithdraw: (Int) -> Unit, onCheckDeposit: (Long) -> Unit) {
    var amount by remember { mutableStateOf("100") }
    Column(Modifier.fillMaxSize().verticalScroll(androidx.compose.foundation.rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionTitle("Your wallet", "M-Pesa deposits and withdrawals")
        Column(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(18.dp)).padding(20.dp)) {
            Text("AVAILABLE BALANCE", color = Muted, fontSize = 11.sp)
            Text(String.format(java.util.Locale.US, "KES %,.2f", (wallet?.user?.balance ?: 0L) / 100.0), color = Lime, fontSize = 32.sp, fontWeight = FontWeight.Bold)
        }
        OutlinedTextField(amount, { amount = it.filter(Char::isDigit) }, label = { Text("Amount (KES)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
        Button(enabled = signedIn && config?.deposits_enabled == true, onClick = { if (signedIn) onDeposit(amount.toIntOrNull() ?: 0) else onLogin() },
            modifier = Modifier.fillMaxWidth()) { Text("Deposit with M-Pesa") }
        OutlinedButton(enabled = signedIn && config?.withdrawals_enabled == true, onClick = { if (signedIn) onWithdraw(amount.toIntOrNull() ?: 0) else onLogin() },
            modifier = Modifier.fillMaxWidth()) { Text("Withdraw to M-Pesa") }
        if (config?.deposits_enabled == false || config?.withdrawals_enabled == false) {
            Text("Payments are currently disabled by the server configuration.", color = Muted, fontSize = 12.sp)
        }
        Text("A payment is credited only after server confirmation. Avoid repeating pending requests.",
            color = Muted, fontSize = 12.sp)
        Text("Recent transactions", fontWeight = FontWeight.Bold)
        wallet?.transactions?.forEach { txn ->
            Row(
                Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(10.dp)).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("${txn.kind ?: "Payment"} · KES ${txn.amount_kes ?: 0}")
                    Text(txn.status ?: "unknown", color = Muted, fontSize = 12.sp)
                    if (!txn.receipt.isNullOrBlank()) Text(txn.receipt, color = Muted, fontSize = 10.sp)
                }
                if (txn.kind == "deposit" && txn.status == "pending" && txn.id != null) {
                    TextButton(onClick = { onCheckDeposit(txn.id) }) { Text("Refresh") }
                }
            }
        }
    }
}

@Composable private fun HistoryPage(bets: List<BetDto>) {
    Column {
        SectionTitle("Bet history", "Your recent game activity")
        if (bets.isEmpty()) Text("No bets to show. Sign in to load your history.", color = Muted)
        else LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(bets) { bet ->
                Row(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(12.dp)).padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    Column { Text("Round ${bet.round_id ?: "—"}"); Text("Slot ${bet.slot ?: 1}", color = Muted, fontSize = 11.sp) }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(String.format(java.util.Locale.US, "KES %,.2f", (bet.amount ?: 0L) / 100.0)); Text(bet.status ?: "Unknown", color = Lime, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable private fun AccountPage(
    user: UserDto?, onSignIn: () -> Unit, onSignOut: () -> Unit,
    onSetLimit: (Int) -> Unit, onExclude: (Int) -> Unit
) {
    var limit by remember(user?.deposit_limit_kes) { mutableStateOf(user?.deposit_limit_kes?.toString() ?: "") }
    var days by remember { mutableStateOf("7") }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionTitle("Account", "Security and responsible play")
        if (user == null) {
            Button(onClick = onSignIn) { Text("Sign in / Create account") }
        } else {
            Text(user.email ?: user.phone ?: "PAABET player", fontWeight = FontWeight.Bold)
            Text(if (user.phone_verified) "Phone verified" else "Phone not yet verified", color = Muted)
            OutlinedButton(onClick = onSignOut) { Text("Sign out") }
            Divider(color = Panel)
            Text("Daily deposit limit (KES)", fontWeight = FontWeight.Bold)
            OutlinedTextField(
                value = limit, onValueChange = { limit = it.filter(Char::isDigit) },
                label = { Text("Limit per rolling 24 hours") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                enabled = limit.toIntOrNull() != null,
                onClick = { limit.toIntOrNull()?.let(onSetLimit) }
            ) { Text("Request deposit limit change") }
            Divider(color = Panel)
            Text("Self-exclusion", fontWeight = FontWeight.Bold)
            Text("Self-exclusion prevents betting for the chosen period. This action may not be reversible early.",
                color = Muted, fontSize = 12.sp)
            OutlinedTextField(
                value = days, onValueChange = { days = it.filter(Char::isDigit) },
                label = { Text("Number of days (1–3650)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                enabled = (days.toIntOrNull() ?: 0) in 1..3650,
                onClick = { days.toIntOrNull()?.let(onExclude) }
            ) { Text("Confirm self-exclusion") }
        }
        Divider(color = Panel)
        Text("Responsible play", fontWeight = FontWeight.Bold)
        Text("18+ only. Gambling can be addictive. Only stake what you can afford to lose. If gambling stops being fun, take a break and seek support.",
            color = Muted)
    }
}

@Composable private fun AuthDialog(onDismiss: () -> Unit,
    onSubmit: (String, String, Boolean, String, Boolean) -> Unit, busy: Boolean) {
    var register by remember { mutableStateOf(false) }
    var identifier by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var ageConfirmed by remember { mutableStateOf(false) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(if (register) "Create account" else "Sign in") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                if (register) {
                    OutlinedTextField(phone, { phone = it }, label = { Text("M-Pesa phone number") })
                    OutlinedTextField(identifier, { identifier = it }, label = { Text("Email address") })
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = ageConfirmed, onCheckedChange = { ageConfirmed = it })
                        Text("I confirm I am 18 or older", fontSize = 12.sp)
                    }
                } else {
                    OutlinedTextField(identifier, { identifier = it }, label = { Text("Phone or verified email") })
                }
                OutlinedTextField(password, { password = it }, label = { Text("Password") },
                    visualTransformation = PasswordVisualTransformation())
                TextButton(onClick = { register = !register }) {
                    Text(if (register) "Already registered? Sign in" else "Create an account")
                }
            }
        },
        confirmButton = { Button(enabled = !busy && (!register || ageConfirmed), onClick = { onSubmit(identifier, password, register, phone, ageConfirmed) }) {
            Text(if (busy) "Please wait…" else if (register) "Register" else "Sign in")
        } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}


@Composable
private fun OtpDialog(
    phone: String?, busy: Boolean, onDismiss: () -> Unit,
    onResend: () -> Unit, onVerify: (String) -> Unit
) {
    var code by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Verify sign-in") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Enter the six-digit SMS code sent to ${phone ?: "your registered phone"}.")
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.filter(Char::isDigit).take(6) },
                    label = { Text("SMS code") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
                TextButton(onClick = onResend) { Text("Resend code") }
            }
        },
        confirmButton = {
            Button(enabled = !busy && code.length == 6, onClick = { onVerify(code) }) { Text("Verify") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
