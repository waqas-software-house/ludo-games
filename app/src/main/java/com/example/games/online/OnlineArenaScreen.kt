package com.example.games.online

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.MailOutline
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.audio.LocalSoundFx
import com.example.data.ArcadeRepository
import com.example.data.ArcadeSettings
import com.example.data.FriendInvite
import com.example.data.GameKey
import com.example.data.MatchOutcome
import com.example.data.MatchRoom
import com.example.data.PlayEnvironmentMode
import com.example.data.UiState
import com.example.games.carrom.CarromBoardCanvas
import com.example.games.carrom.CarromPhysics
import com.example.games.carrom.CarromPiece
import com.example.games.carrom.CoinType
import com.example.games.ludo.DiceFaceView
import com.example.games.ludo.LudoBoardCanvas
import com.example.games.ludo.LudoBoardGeometry
import com.example.games.ludo.LudoColor
import com.example.ui.hub.GameResultBanner
import com.example.ui.hub.GameTopBar
import com.example.ui.hub.ScorePill
import com.example.ui.theme.ArcadeCyan
import com.example.ui.theme.CarromQueenRed
import com.example.ui.theme.CinematicStudioStage
import com.example.ui.theme.CrimsonAccent
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.RoyalGold
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import kotlin.random.Random

@Composable
fun OnlineArenaScreen(
    settings: ArcadeSettings,
    environmentMode: PlayEnvironmentMode,
    currentUserId: String?,
    displayName: String,
    repository: ArcadeRepository?,
    waitingRoomsState: UiState<List<MatchRoom>>,
    myRoomsState: UiState<List<MatchRoom>>,
    incomingInvitesState: UiState<List<FriendInvite>>,
    onCreateRoom: (
        gameKey: GameKey,
        hostName: String,
        initialPayload: String,
        isPrivate: Boolean,
        invitedUids: List<String>,
        onCreated: (String) -> Unit
    ) -> Unit,
    onJoinRoom: (roomCode: String, guestName: String, onJoined: (MatchRoom) -> Unit) -> Unit,
    onSendFriendInvite: (toUid: String, senderName: String, roomCode: String, gameKey: GameKey) -> Unit,
    onRespondInvite: (invite: FriendInvite, accept: Boolean, guestName: String, onJoined: (MatchRoom) -> Unit) -> Unit,
    onRecordOnlineMatch: (gameKey: GameKey, score: Long, outcome: MatchOutcome) -> Unit,
    onRequireOnlineAuth: () -> Unit,
    onBack: () -> Unit
) {
    var activeRoomCode by remember { mutableStateOf<String?>(null) }

    if (environmentMode == PlayEnvironmentMode.OFFLINE || repository == null || currentUserId == null) {
        BackHandler(onBack = onBack)
        OfflineOnlineGateScreen(
            onRequireOnlineAuth = onRequireOnlineAuth,
            onBack = onBack
        )
        return
    }

    val roomCode = activeRoomCode
    if (roomCode == null) {
        BackHandler(onBack = onBack)
        OnlineLobbyScreen(
            currentUserId = currentUserId,
            displayName = displayName,
            waitingRoomsState = waitingRoomsState,
            myRoomsState = myRoomsState,
            incomingInvitesState = incomingInvitesState,
            onHostRoom = { gameKey, isPrivate, friendUid ->
                val initialPayload = if (gameKey == GameKey.LUDO) {
                    OnlineMatchSerializer.initialLudoPayload()
                } else {
                    OnlineMatchSerializer.initialCarromPayload()
                }
                val invited = friendUid.trim().takeIf { it.isNotEmpty() }?.let { listOf(it) } ?: emptyList()
                onCreateRoom(gameKey, displayName, initialPayload, isPrivate, invited) { code ->
                    activeRoomCode = code
                    if (friendUid.isNotBlank()) {
                        onSendFriendInvite(friendUid.trim(), displayName, code, gameKey)
                    }
                }
            },
            onJoinCode = { code ->
                onJoinRoom(code, displayName) { joined ->
                    activeRoomCode = joined.roomCode.ifBlank { code.trim().uppercase() }
                }
            },
            onRespondInvite = { invite, accept ->
                onRespondInvite(invite, accept, displayName) { joined ->
                    activeRoomCode = joined.roomCode.ifBlank { invite.roomCode }
                }
            },
            onBack = onBack
        )
    } else {
        BackHandler { activeRoomCode = null }
        ActiveOnlineMatchScreen(
            settings = settings,
            roomCode = roomCode,
            currentUserId = currentUserId,
            displayName = displayName,
            repository = repository,
            onSendFriendInvite = onSendFriendInvite,
            onRecordOnlineMatch = onRecordOnlineMatch,
            onLeaveToLobby = { activeRoomCode = null },
            onBackToHub = onBack
        )
    }
}

@Composable
private fun OfflineOnlineGateScreen(
    onRequireOnlineAuth: () -> Unit,
    onBack: () -> Unit
) {
    CinematicStudioStage(accentColor = ArcadeCyan, is3DActive = true) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            GameTopBar(
                title = "Online Arena",
                subtitle = "Live 3D Multiplayer Rooms",
                accentColor = ArcadeCyan,
                onBack = onBack
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(26.dp),
                    border = BorderStroke(1.5.dp, ArcadeCyan.copy(alpha = 0.45f)),
                    modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(ArcadeCyan.copy(alpha = 0.16f))
                                .border(1.5.dp, ArcadeCyan, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CloudDone,
                                contentDescription = "Online Required",
                                tint = ArcadeCyan,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                        Text(
                            text = "Sign In for Online Arena",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "Play instantly offline anytime, or sign in with Google to host public & private rooms, send friend invites, resume matches, and climb global leaderboards.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Button(
                            onClick = onRequireOnlineAuth,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = RoyalGold,
                                contentColor = Color(0xFF0A0F1F)
                            ),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("online_gate_signin_button")
                        ) {
                            Icon(Icons.Rounded.Login, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Sign in with Google", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = onBack,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Text("Continue Offline", color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OnlineLobbyScreen(
    currentUserId: String,
    displayName: String,
    waitingRoomsState: UiState<List<MatchRoom>>,
    myRoomsState: UiState<List<MatchRoom>>,
    incomingInvitesState: UiState<List<FriendInvite>>,
    onHostRoom: (gameKey: GameKey, isPrivate: Boolean, friendUid: String) -> Unit,
    onJoinCode: (String) -> Unit,
    onRespondInvite: (FriendInvite, Boolean) -> Unit,
    onBack: () -> Unit
) {
    var codeInput by remember { mutableStateOf("") }
    var isPrivateRoom by remember { mutableStateOf(false) }
    var inviteUidInput by remember { mutableStateOf("") }
    var copiedUid by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current

    val invites = (incomingInvitesState as? UiState.Success)?.data ?: emptyList()
    val myRooms = (myRoomsState as? UiState.Success)?.data ?: emptyList()

    CinematicStudioStage(accentColor = EmeraldAccent, is3DActive = true) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            GameTopBar(
                title = "Online Arena",
                subtitle = "Live Cloud Tables • $displayName",
                accentColor = EmeraldAccent,
                onBack = onBack
            )

            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Player ID share chip for friend invites
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Your Player UID (Share for Friend Invites)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = currentUserId,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ArcadeCyan,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(currentUserId))
                                    copiedUid = true
                                }
                            ) {
                                Icon(
                                    imageVector = if (copiedUid) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                    contentDescription = "Copy Player UID",
                                    tint = if (copiedUid) EmeraldAccent else ArcadeCyan
                                )
                            }
                        }
                    }
                }

                // Incoming friend invitations
                if (invites.isNotEmpty()) {
                    item {
                        Text(
                            text = "Friend Invitations (${invites.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = RoyalGold
                        )
                    }
                    items(invites, key = { it.id }) { invite ->
                        val gKey = GameKey.fromId(invite.gameKey)
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(1.5.dp, RoyalGold.copy(alpha = 0.65f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp).fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Rounded.MailOutline, contentDescription = null, tint = RoyalGold)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${invite.fromName} invited you",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "${gKey.title} • Room #${invite.roomCode}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                OutlinedButton(
                                    onClick = { onRespondInvite(invite, false) },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text("Decline", color = CrimsonAccent)
                                }
                                Button(
                                    onClick = { onRespondInvite(invite, true) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = EmeraldAccent,
                                        contentColor = Color(0xFF0A0F1F)
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text("Accept", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                // Active / resumable matches
                if (myRooms.isNotEmpty()) {
                    item {
                        Text(
                            text = "Resume Active Matches",
                            style = MaterialTheme.typography.titleMedium,
                            color = EmeraldAccent
                        )
                    }
                    items(myRooms, key = { "my_${it.roomCode}" }) { room ->
                        val gameKey = GameKey.fromId(room.gameKey)
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(1.2.dp, EmeraldAccent.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onJoinCode(room.roomCode) }
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp).fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${gameKey.title} • #${room.roomCode}",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = room.statusMessage,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Button(
                                    onClick = { onJoinCode(room.roomCode) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = EmeraldAccent,
                                        contentColor = Color(0xFF0A0F1F)
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text("Resume", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                // Host Room Card (Public or Private + Optional Friend Invite)
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(24.dp),
                        border = BorderStroke(1.dp, RoyalGold.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Rounded.Groups, contentDescription = null, tint = RoyalGold)
                                    Text(
                                        text = "Host a Live 3D Match",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isPrivateRoom) Icons.Rounded.Lock else Icons.Rounded.Public,
                                        contentDescription = null,
                                        tint = if (isPrivateRoom) RoyalGold else EmeraldAccent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Column {
                                        Text(
                                            text = if (isPrivateRoom) "Private Invite-Only Room" else "Public Waiting Lobby",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = if (isPrivateRoom) "Hidden from public list — join via code or invite" else "Visible to all players in Open Tables",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Switch(
                                    checked = isPrivateRoom,
                                    onCheckedChange = { isPrivateRoom = it },
                                    colors = SwitchDefaults.colors(checkedThumbColor = RoyalGold)
                                )
                            }

                            if (isPrivateRoom) {
                                OutlinedTextField(
                                    value = inviteUidInput,
                                    onValueChange = { if (it.length <= 64) inviteUidInput = it },
                                    label = { Text("Friend UID (Optional)") },
                                    singleLine = true,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = RoyalGold,
                                        unfocusedBorderColor = MaterialTheme.colorScheme.outline
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = { onHostRoom(GameKey.LUDO, isPrivateRoom, inviteUidInput) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = RoyalGold,
                                        contentColor = Color(0xFF0A0F1F)
                                    ),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(50.dp)
                                        .testTag("host_ludo_room_button")
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Ludo Room", fontWeight = FontWeight.Bold)
                                }
                                Button(
                                    onClick = { onHostRoom(GameKey.CARROM, isPrivateRoom, inviteUidInput) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = EmeraldAccent,
                                        contentColor = Color(0xFF0A0F1F)
                                    ),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(50.dp)
                                        .testTag("host_carrom_room_button")
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Carrom Room", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                // Join by Code
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = codeInput,
                                onValueChange = { raw ->
                                    if (raw.length <= 12) codeInput = raw.uppercase()
                                },
                                label = { Text("Enter Room Code") },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = ArcadeCyan,
                                    unfocusedBorderColor = MaterialTheme.colorScheme.outline
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("join_room_code_input")
                            )
                            Button(
                                onClick = { onJoinCode(codeInput) },
                                enabled = codeInput.trim().length >= 4,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ArcadeCyan,
                                    contentColor = Color(0xFF0A0F1F)
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .height(54.dp)
                                    .testTag("join_room_code_button")
                            ) {
                                Text("Join", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                item {
                    Text(
                        text = "Public Waiting Tables",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                when (waitingRoomsState) {
                    is UiState.Loading -> {
                        item {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = RoyalGold)
                            }
                        }
                    }
                    is UiState.Error -> {
                        item {
                            Surface(
                                color = CrimsonAccent.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = waitingRoomsState.message,
                                    color = CrimsonAccent,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                    }
                    is UiState.Success -> {
                        val rooms = waitingRoomsState.data
                        if (rooms.isEmpty()) {
                            item {
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(18.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(22.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.SportsEsports,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(30.dp)
                                        )
                                        Text(
                                            text = "No open public tables right now",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "Create a Ludo or Carrom room above, or join a private room by code.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }
                        } else {
                            items(rooms, key = { it.roomCode }) { room ->
                                val gameKey = GameKey.fromId(room.gameKey)
                                val accent = if (gameKey == GameKey.LUDO) RoyalGold else EmeraldAccent
                                val isHost = room.hostUid == currentUserId
                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(18.dp),
                                    border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onJoinCode(room.roomCode) }
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .padding(14.dp)
                                            .fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Surface(
                                                    color = accent.copy(alpha = 0.2f),
                                                    shape = RoundedCornerShape(6.dp)
                                                ) {
                                                    Text(
                                                        text = gameKey.title.uppercase(),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = accent,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                    )
                                                }
                                                Text(
                                                    text = "#${room.roomCode}",
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                text = "Host: ${room.hostName}",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Button(
                                            onClick = { onJoinCode(room.roomCode) },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = accent,
                                                contentColor = Color(0xFF0A0F1F)
                                            ),
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.height(48.dp)
                                        ) {
                                            Text(if (isHost) "Resume" else "Join", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActiveOnlineMatchScreen(
    settings: ArcadeSettings,
    roomCode: String,
    currentUserId: String,
    displayName: String,
    repository: ArcadeRepository,
    onSendFriendInvite: (toUid: String, senderName: String, roomCode: String, gameKey: GameKey) -> Unit,
    onRecordOnlineMatch: (gameKey: GameKey, score: Long, outcome: MatchOutcome) -> Unit,
    onLeaveToLobby: () -> Unit,
    onBackToHub: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var is3DView by remember { mutableStateOf(true) }
    var syncError by remember { mutableStateOf<String?>(null) }
    var inviteFriendUid by remember { mutableStateOf("") }

    val roomState by produceState<MatchRoom?>(initialValue = null, key1 = roomCode) {
        repository.observeMatchRoom(roomCode)
            .catch { err ->
                syncError = err.localizedMessage ?: "Room connection closed"
            }
            .collect { value = it }
    }

    val room = roomState
    if (room == null) {
        CinematicStudioStage(accentColor = ArcadeCyan, is3DActive = true) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                GameTopBar(
                    title = "Room #$roomCode",
                    subtitle = "Connecting...",
                    accentColor = ArcadeCyan,
                    onBack = onLeaveToLobby
                )
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(24.dp)
                    ) {
                        if (syncError != null) {
                            Text(syncError ?: "Room closed", color = CrimsonAccent, textAlign = TextAlign.Center)
                            Button(onClick = onLeaveToLobby) { Text("Back to Lobby") }
                        } else {
                            CircularProgressIndicator(color = RoyalGold)
                            Text("Syncing live 3D table...", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        return
    }

    val gameKey = GameKey.fromId(room.gameKey)
    val mySeat = when (currentUserId) {
        room.hostUid -> 1
        room.guestUid -> 2
        else -> 0
    }

    var recordedMatchEnd by remember(room.roomCode) { mutableStateOf(false) }
    LaunchedEffect(room.winnerSeat, room.roomCode) {
        if (room.winnerSeat != 0L && mySeat in 1..2 && !recordedMatchEnd) {
            recordedMatchEnd = true
            val won = room.winnerSeat.toInt() == mySeat
            val score = if (won) 180L else 60L
            val outcome = if (won) MatchOutcome.WIN else MatchOutcome.LOSS
            onRecordOnlineMatch(gameKey, score, outcome)
        }
    }

    val accent = if (gameKey == GameKey.LUDO) RoyalGold else EmeraldAccent

    CinematicStudioStage(
        accentColor = accent,
        is3DActive = is3DView
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            GameTopBar(
                title = "${gameKey.title} • #$roomCode",
                subtitle = if (room.status == "waiting") {
                    if (room.isPrivate) "Private Room • Waiting" else "Waiting for challenger"
                } else if (is3DView) {
                    "Live Online • OpenGL 3D"
                } else {
                    "Live Online • Top View"
                },
                accentColor = accent,
                onBack = onLeaveToLobby,
                actions = {
                    IconButton(
                        onClick = { is3DView = !is3DView },
                        modifier = Modifier.testTag("online_3d_toggle")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ViewInAr,
                            contentDescription = "Toggle 3D / Top View",
                            tint = if (is3DView) accent else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            )

            Column(
                modifier = Modifier
                    .widthIn(max = 620.dp)
                    .fillMaxSize()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ScorePill(
                        label = if (mySeat == 1) "Seat 1 (You)" else "Seat 1 (Host)",
                        value = room.hostName.ifBlank { "Player 1" },
                        accent = if (room.turnSeat == 1L && room.status == "active") RoyalGold else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    ScorePill(
                        label = if (mySeat == 2) "Seat 2 (You)" else "Seat 2",
                        value = room.guestName.ifBlank { "Waiting..." },
                        accent = if (room.turnSeat == 2L && room.status == "active") ArcadeCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                }

                if (room.status == "waiting") {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(24.dp),
                            border = BorderStroke(1.5.dp, accent.copy(alpha = 0.55f)),
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(22.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator(color = accent)
                                Text(
                                    text = "Room Code: ${room.roomCode}",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = accent,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Share this code or send an invite by Friend UID. The live 3D table begins automatically when they join.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                if (mySeat == 1) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedTextField(
                                            value = inviteFriendUid,
                                            onValueChange = { if (it.length <= 64) inviteFriendUid = it },
                                            label = { Text("Friend UID") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Button(
                                            onClick = {
                                                if (inviteFriendUid.isNotBlank()) {
                                                    onSendFriendInvite(inviteFriendUid.trim(), displayName, room.roomCode, gameKey)
                                                    inviteFriendUid = ""
                                                }
                                            },
                                            enabled = inviteFriendUid.isNotBlank(),
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.height(52.dp)
                                        ) {
                                            Icon(Icons.Rounded.Send, contentDescription = "Send Invite", modifier = Modifier.size(18.dp))
                                        }
                                    }

                                    OutlinedButton(
                                        onClick = {
                                            scope.launch {
                                                repository.deleteMatchRoom(room.roomCode)
                                                onLeaveToLobby()
                                            }
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        border = BorderStroke(1.dp, CrimsonAccent.copy(alpha = 0.5f)),
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Icon(Icons.Rounded.Close, contentDescription = null, tint = CrimsonAccent)
                                        Spacer(Modifier.width(6.dp))
                                        Text("Cancel Table", color = CrimsonAccent)
                                    }
                                }
                            }
                        }
                    }
                } else if (gameKey == GameKey.LUDO) {
                    OnlineLudoBoardSection(
                        settings = settings,
                        room = room,
                        mySeat = mySeat,
                        is3DView = is3DView,
                        repository = repository,
                        onLeaveToLobby = onLeaveToLobby,
                        onBackToHub = onBackToHub,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    OnlineCarromBoardSection(
                        settings = settings,
                        room = room,
                        mySeat = mySeat,
                        is3DView = is3DView,
                        repository = repository,
                        onLeaveToLobby = onLeaveToLobby,
                        onBackToHub = onBackToHub,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun OnlineLudoBoardSection(
    settings: ArcadeSettings,
    room: MatchRoom,
    mySeat: Int,
    is3DView: Boolean,
    repository: ArcadeRepository,
    onLeaveToLobby: () -> Unit,
    onBackToHub: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val soundFx = LocalSoundFx.current
    val haptics = LocalHapticFeedback.current
    val snapshot = remember(room.boardPayload) { OnlineMatchSerializer.decodeLudo(room.boardPayload) }
    val activeColor = if (room.turnSeat == 1L) LudoColor.RED else LudoColor.YELLOW
    val isMyTurn = room.status == "active" && room.turnSeat.toInt() == mySeat
    var isRolling by remember { mutableStateOf(false) }
    var displayDice by remember(snapshot.diceValue) { mutableStateOf(snapshot.diceValue) }
    var isUpdating by remember { mutableStateOf(false) }

    val legalIndices = remember(snapshot, activeColor, isMyTurn) {
        if (isMyTurn && snapshot.hasRolled) {
            snapshot.tokens
                .filter { it.color == activeColor && LudoBoardGeometry.isMoveLegal(it, snapshot.diceValue) }
                .map { it.index }
                .toSet()
        } else emptySet()
    }

    suspend fun pushLudoMove(tokenIndex: Int, rolledValue: Int, sixes: Int) {
        val currentTokens = snapshot.tokens
        val moving = currentTokens.firstOrNull { it.color == activeColor && it.index == tokenIndex } ?: return
        val nextProg = if (moving.isInYard) 0 else moving.progress + rolledValue
        var updatedTokens = currentTokens.map { tok ->
            if (tok.color == activeColor && tok.index == tokenIndex) tok.copy(progress = nextProg) else tok
        }
        val movedTok = updatedTokens.first { it.color == activeColor && it.index == tokenIndex }
        var captured = false
        val landedTrack = LudoBoardGeometry.trackIndexFor(activeColor, movedTok.progress)
        if (landedTrack != null && landedTrack !in LudoBoardGeometry.SAFE_TRACK_INDICES) {
            val victims = updatedTokens.filter {
                it.color != activeColor && !it.isInYard && !it.isFinished &&
                    LudoBoardGeometry.trackIndexFor(it.color, it.progress) == landedTrack
            }
            if (victims.isNotEmpty()) {
                captured = true
                soundFx.playCapture()
                updatedTokens = updatedTokens.map { tok ->
                    if (victims.any { v -> v.color == tok.color && v.index == tok.index }) {
                        tok.copy(progress = -1)
                    } else tok
                }
            } else {
                soundFx.playMoveTick()
            }
        } else {
            soundFx.playMoveTick()
        }

        val won = updatedTokens.count { it.color == activeColor && it.isFinished } == 4
        if (won) {
            soundFx.playWin()
            val payload = OnlineMatchSerializer.encodeLudo(
                OnlineLudoSnapshot(updatedTokens, rolledValue, hasRolled = false, consecutiveSixes = 0)
            )
            repository.updateMatchRoomState(
                roomCode = room.roomCode,
                turnSeat = room.turnSeat,
                winnerSeat = mySeat.toLong(),
                status = "finished",
                boardPayload = payload,
                statusMessage = "${activeColor.displayName} wins the match!",
                moveSeq = room.moveSeq + 1
            )
            return
        }

        val bonus = rolledValue == 6 || captured || movedTok.isFinished
        val nextSeat = if (bonus) room.turnSeat else if (room.turnSeat == 1L) 2L else 1L
        val nextMsg = if (bonus) {
            "${activeColor.displayName} gets a bonus roll!"
        } else {
            val nextColor = if (nextSeat == 1L) LudoColor.RED else LudoColor.YELLOW
            "${nextColor.displayName}'s turn"
        }
        val payload = OnlineMatchSerializer.encodeLudo(
            OnlineLudoSnapshot(
                tokens = updatedTokens,
                diceValue = rolledValue,
                hasRolled = false,
                consecutiveSixes = if (bonus) sixes else 0
            )
        )
        repository.updateMatchRoomState(
            roomCode = room.roomCode,
            turnSeat = nextSeat,
            winnerSeat = 0L,
            status = "active",
            boardPayload = payload,
            statusMessage = nextMsg,
            moveSeq = room.moveSeq + 1
        )
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            val pulseTransition = rememberInfiniteTransition(label = "online_ludo_pulse")
            val pulseAlpha by pulseTransition.animateFloat(
                initialValue = 0.35f,
                targetValue = 0.95f,
                animationSpec = infiniteRepeatable(animation = tween(550), repeatMode = RepeatMode.Reverse),
                label = "pulseAlpha"
            )
            val boardSide = kotlin.math.min(maxWidth.value, maxHeight.value).dp
            Box(
                modifier = Modifier
                    .size(boardSide)
                    .aspectRatio(1f),
                contentAlignment = Alignment.Center
            ) {
                LudoBoardCanvas(
                    tokens = snapshot.tokens,
                    currentTurnColor = activeColor,
                    hasRolled = snapshot.hasRolled,
                    isCurrentHuman = isMyTurn && !isUpdating,
                    legalTokenIndices = legalIndices,
                    pulseAlpha = pulseAlpha,
                    is3DView = is3DView,
                    settings = settings,
                    onTokenTapped = { idx ->
                        if (!isMyTurn || isUpdating || !snapshot.hasRolled) return@LudoBoardCanvas
                        soundFx.triggerHaptic(haptics)
                        isUpdating = true
                        scope.launch {
                            pushLudoMove(idx, snapshot.diceValue, snapshot.consecutiveSixes)
                            isUpdating = false
                        }
                    }
                )
            }

            this@Column.AnimatedVisibility(
                visible = room.winnerSeat != 0L,
                modifier = Modifier.align(Alignment.Center)
            ) {
                val iWon = room.winnerSeat.toInt() == mySeat
                GameResultBanner(
                    title = if (iWon) "Victory!" else "Opponent Won",
                    subtitle = "Online Ludo Royal completed",
                    scoreText = if (iWon) "+180 Arcade XP" else "+60 Arcade XP",
                    accentColor = RoyalGold,
                    primaryActionLabel = "Lobby",
                    onPrimaryAction = onLeaveToLobby,
                    onBackToHub = onBackToHub
                )
            }
        }

        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp).fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isMyTurn) "YOUR TURN (${activeColor.displayName})" else "WAITING FOR ${activeColor.displayName.uppercase()}",
                        style = MaterialTheme.typography.labelSmall,
                        color = activeColor.primaryColor
                    )
                    Text(
                        text = room.statusMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2
                    )
                }
                Spacer(Modifier.width(12.dp))
                DiceFaceView(value = displayDice, accent = activeColor.primaryColor, isRolling = isRolling)
                Spacer(Modifier.width(10.dp))
                Button(
                    onClick = {
                        if (!isMyTurn || snapshot.hasRolled || isRolling || isUpdating) return@Button
                        soundFx.triggerHaptic(haptics, heavy = true)
                        isUpdating = true
                        isRolling = true
                        scope.launch {
                            soundFx.playDiceRoll()
                            repeat(5) {
                                displayDice = Random.nextInt(1, 7)
                                delay(45)
                            }
                            val rolled = Random.nextInt(1, 7)
                            displayDice = rolled
                            isRolling = false

                            val newSixes = if (rolled == 6) snapshot.consecutiveSixes + 1 else 0
                            val nextSeat = if (room.turnSeat == 1L) 2L else 1L
                            if (newSixes >= 3) {
                                val payload = OnlineMatchSerializer.encodeLudo(
                                    snapshot.copy(diceValue = rolled, hasRolled = false, consecutiveSixes = 0)
                                )
                                repository.updateMatchRoomState(
                                    roomCode = room.roomCode,
                                    turnSeat = nextSeat,
                                    winnerSeat = 0L,
                                    status = "active",
                                    boardPayload = payload,
                                    statusMessage = "${activeColor.displayName} rolled three 6s — turn passed!",
                                    moveSeq = room.moveSeq + 1
                                )
                            } else {
                                val legal = snapshot.tokens
                                    .filter { it.color == activeColor && LudoBoardGeometry.isMoveLegal(it, rolled) }
                                    .map { it.index }
                                if (legal.isEmpty()) {
                                    val payload = OnlineMatchSerializer.encodeLudo(
                                        snapshot.copy(diceValue = rolled, hasRolled = false, consecutiveSixes = 0)
                                    )
                                    repository.updateMatchRoomState(
                                        roomCode = room.roomCode,
                                        turnSeat = nextSeat,
                                        winnerSeat = 0L,
                                        status = "active",
                                        boardPayload = payload,
                                        statusMessage = "${activeColor.displayName} rolled $rolled — no legal move",
                                        moveSeq = room.moveSeq + 1
                                    )
                                } else if (legal.size == 1) {
                                    pushLudoMove(legal.first(), rolled, newSixes)
                                } else {
                                    val payload = OnlineMatchSerializer.encodeLudo(
                                        snapshot.copy(diceValue = rolled, hasRolled = true, consecutiveSixes = newSixes)
                                    )
                                    repository.updateMatchRoomState(
                                        roomCode = room.roomCode,
                                        turnSeat = room.turnSeat,
                                        winnerSeat = 0L,
                                        status = "active",
                                        boardPayload = payload,
                                        statusMessage = "${activeColor.displayName} rolled $rolled — select a pawn",
                                        moveSeq = room.moveSeq + 1
                                    )
                                }
                            }
                            isUpdating = false
                        }
                    },
                    enabled = isMyTurn && !snapshot.hasRolled && !isRolling && !isUpdating,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = activeColor.primaryColor,
                        contentColor = Color.White,
                        disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.height(48.dp).testTag("online_ludo_roll_button")
                ) {
                    Icon(Icons.Rounded.Casino, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Roll", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun OnlineCarromBoardSection(
    settings: ArcadeSettings,
    room: MatchRoom,
    mySeat: Int,
    is3DView: Boolean,
    repository: ArcadeRepository,
    onLeaveToLobby: () -> Unit,
    onBackToHub: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val soundFx = LocalSoundFx.current
    val haptics = LocalHapticFeedback.current
    val snapshot = remember(room.boardPayload) { OnlineMatchSerializer.decodeCarrom(room.boardPayload) }

    val turnPlayer = room.turnSeat.toInt().coerceIn(1, 2)
    val isMyTurn = room.status == "active" && turnPlayer == mySeat
    val activeBaselineY = if (turnPlayer == 1) CarromPhysics.BASELINE_BOTTOM_Y else CarromPhysics.BASELINE_TOP_Y

    var strikerX by remember(room.moveSeq) {
        mutableFloatStateOf(CarromPhysics.findNearestClearBaselineX(snapshot.pieces, 500f, activeBaselineY))
    }
    var animatingPieces by remember { mutableStateOf<List<CarromPiece>?>(null) }
    val isShooting = animatingPieces != null

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ScorePill("White (S1)", "${snapshot.p1Score}", RoyalGold, Modifier.weight(1f))
            ScorePill(
                label = "Queen",
                value = when {
                    snapshot.queenOwner == 1 -> "S1 (+50)"
                    snapshot.queenOwner == 2 -> "S2 (+50)"
                    snapshot.queenPendingPlayer != null -> "Cover!"
                    else -> "On Board"
                },
                accent = CarromQueenRed,
                modifier = Modifier.weight(1f)
            )
            ScorePill("Black (S2)", "${snapshot.p2Score}", ArcadeCyan, Modifier.weight(1f))
        }

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            val boardSide = kotlin.math.min(maxWidth.value, maxHeight.value).dp
            Box(
                modifier = Modifier
                    .size(boardSide)
                    .aspectRatio(1f),
                contentAlignment = Alignment.Center
            ) {
                CarromBoardCanvas(
                    pieces = animatingPieces ?: snapshot.pieces,
                    strikerX = strikerX,
                    activePlayer = turnPlayer,
                    isHumanTurn = isMyTurn,
                    isShooting = isShooting,
                    is3DView = is3DView,
                    settings = settings,
                    onShoot = { vx, vy ->
                        if (!isMyTurn || isShooting) return@CarromBoardCanvas
                        soundFx.triggerHaptic(haptics, heavy = true)
                        soundFx.playStrike()
                        scope.launch {
                            var simList = snapshot.pieces.map { p ->
                                if (p.type == CoinType.STRIKER) {
                                    p.copy(x = strikerX, y = activeBaselineY, vx = vx, vy = vy, pocketed = false)
                                } else p
                            }
                            animatingPieces = simList
                            val shotPocketed = mutableListOf<CoinType>()
                            while (true) {
                                val step = CarromPhysics.stepSimulation(simList)
                                if (step.newlyPocketed.isNotEmpty()) {
                                    shotPocketed.addAll(step.newlyPocketed)
                                    soundFx.playPocket()
                                }
                                simList = step.pieces
                                animatingPieces = simList
                                if (!step.anyMoving) break
                                delay(16L)
                            }

                            val strikerFoul = shotPocketed.any { it == CoinType.STRIKER }
                            val nonStriker = shotPocketed.filter { it != CoinType.STRIKER }
                            var p1 = snapshot.p1Score
                            var p2 = snapshot.p2Score
                            var qOwner = snapshot.queenOwner
                            var qPending = snapshot.queenPendingPlayer
                            var finalPieces = simList
                            var keepTurn = false
                            val note: String

                            val ownColor = if (turnPlayer == 1) CoinType.WHITE else CoinType.BLACK
                            val oppColor = if (turnPlayer == 1) CoinType.BLACK else CoinType.WHITE

                            if (strikerFoul) {
                                if (turnPlayer == 1) p1 = (p1 - 10).coerceAtLeast(0) else p2 = (p2 - 10).coerceAtLeast(0)
                                val returnCoin = finalPieces.firstOrNull { it.pocketed && it.type == ownColor }
                                if (returnCoin != null) {
                                    val (rx, ry) = CarromPhysics.findCenterReturnSpot(finalPieces)
                                    finalPieces = finalPieces.map { p ->
                                        if (p.id == returnCoin.id) p.copy(x = rx, y = ry, vx = 0f, vy = 0f, pocketed = false)
                                        else p
                                    }
                                }
                                if (qPending == turnPlayer) {
                                    val (qx, qy) = CarromPhysics.findCenterReturnSpot(finalPieces)
                                    finalPieces = finalPieces.map { p ->
                                        if (p.type == CoinType.QUEEN && p.pocketed) {
                                            p.copy(x = qx, y = qy, vx = 0f, vy = 0f, pocketed = false)
                                        } else p
                                    }
                                    qPending = null
                                }
                                note = "Striker pocketed! Foul (-10 pts & coin returned)"
                            } else {
                                val ownCount = nonStriker.count { it == ownColor }
                                val oppCount = nonStriker.count { it == oppColor }
                                p1 += if (turnPlayer == 1) ownCount * 10 else oppCount * 10
                                p2 += if (turnPlayer == 2) ownCount * 10 else oppCount * 10
                                keepTurn = ownCount > 0 || nonStriker.contains(CoinType.QUEEN)

                                val pocketedQ = nonStriker.contains(CoinType.QUEEN)
                                val pocketedCover = nonStriker.any { it == ownColor }
                                if (qPending == turnPlayer) {
                                    if (pocketedCover) {
                                        qOwner = turnPlayer
                                        qPending = null
                                        if (turnPlayer == 1) p1 += 50 else p2 += 50
                                        keepTurn = true
                                        note = "Queen covered! +50 pts"
                                    } else {
                                        val (qx, qy) = CarromPhysics.findCenterReturnSpot(finalPieces)
                                        finalPieces = finalPieces.map { p ->
                                            if (p.type == CoinType.QUEEN && p.pocketed) {
                                                p.copy(x = qx, y = qy, vx = 0f, vy = 0f, pocketed = false)
                                            } else p
                                        }
                                        qPending = null
                                        keepTurn = false
                                        note = "Queen returned to center."
                                    }
                                } else if (pocketedQ) {
                                    if (pocketedCover) {
                                        qOwner = turnPlayer
                                        if (turnPlayer == 1) p1 += 50 else p2 += 50
                                        keepTurn = true
                                        note = "Queen pocketed & covered!"
                                    } else {
                                        qPending = turnPlayer
                                        keepTurn = true
                                        note = "Queen pocketed — cover on next shot!"
                                    }
                                } else if (ownCount > 0) {
                                    note = "Great strike! Shoot again."
                                } else {
                                    note = "Turn passes."
                                }
                            }

                            val nextSeat = if (keepTurn) turnPlayer.toLong() else if (turnPlayer == 1) 2L else 1L
                            val nextBaseY = if (nextSeat == 1L) CarromPhysics.BASELINE_BOTTOM_Y else CarromPhysics.BASELINE_TOP_Y
                            val clearX = CarromPhysics.findNearestClearBaselineX(finalPieces, 500f, nextBaseY)
                            finalPieces = finalPieces.map { p ->
                                if (p.type == CoinType.STRIKER) p.copy(x = clearX, y = nextBaseY, vx = 0f, vy = 0f, pocketed = false)
                                else p
                            }

                            val whiteLeft = finalPieces.count { !it.pocketed && it.type == CoinType.WHITE }
                            val blackLeft = finalPieces.count { !it.pocketed && it.type == CoinType.BLACK }
                            val done = (whiteLeft == 0 || blackLeft == 0) && qPending == null
                            val winner = when {
                                !done -> 0L
                                whiteLeft == 0 -> 1L
                                blackLeft == 0 -> 2L
                                p1 >= p2 -> 1L
                                else -> 2L
                            }

                            val nextPayload = OnlineMatchSerializer.encodeCarrom(
                                OnlineCarromSnapshot(
                                    pieces = finalPieces,
                                    p1Score = p1,
                                    p2Score = p2,
                                    queenOwner = qOwner,
                                    queenPendingPlayer = qPending
                                )
                            )
                            repository.updateMatchRoomState(
                                roomCode = room.roomCode,
                                turnSeat = nextSeat,
                                winnerSeat = winner,
                                status = if (done) "finished" else "active",
                                boardPayload = nextPayload,
                                statusMessage = if (done) "Seat $winner cleared the board!" else note,
                                moveSeq = room.moveSeq + 1
                            )
                            animatingPieces = null
                        }
                    }
                )
            }

            this@Column.AnimatedVisibility(
                visible = room.winnerSeat != 0L,
                modifier = Modifier.align(Alignment.Center)
            ) {
                val iWon = room.winnerSeat.toInt() == mySeat
                GameResultBanner(
                    title = if (iWon) "Victory!" else "Opponent Won",
                    subtitle = "Online Carrom Board completed",
                    scoreText = "Score: ${snapshot.p1Score} — ${snapshot.p2Score}",
                    accentColor = EmeraldAccent,
                    primaryActionLabel = "Lobby",
                    onPrimaryAction = onLeaveToLobby,
                    onBackToHub = onBackToHub
                )
            }
        }

        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (isMyTurn) "YOUR STRIKE" else "OPPONENT STRIKING",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isMyTurn) EmeraldAccent else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Drag striker backward to aim & shoot",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Slider(
                    value = strikerX,
                    onValueChange = { desired ->
                        strikerX = CarromPhysics.findNearestClearBaselineX(snapshot.pieces, desired, activeBaselineY)
                    },
                    valueRange = CarromPhysics.BASELINE_X_MIN..CarromPhysics.BASELINE_X_MAX,
                    enabled = isMyTurn && !isShooting,
                    colors = SliderDefaults.colors(
                        thumbColor = ArcadeCyan,
                        activeTrackColor = EmeraldAccent,
                        inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                )
                Text(
                    text = room.statusMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
            }
        }
    }
}
