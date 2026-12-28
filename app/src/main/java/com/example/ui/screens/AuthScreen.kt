package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.format.AppLocale
import com.example.data.model.ActiveRole
import com.example.ui.components.ErgoHairlineCard
import com.example.ui.components.ErgoTopBar
import com.example.ui.components.InlineNoticeBanner

@Composable
fun AuthScreen(
    locale: AppLocale,
    isBusy: Boolean,
    errorRes: Int?,
    errorDetail: String?,
    infoRes: Int?,
    onToggleLocale: () -> Unit,
    onSignIn: (email: String, password: String) -> Unit,
    onSignUp: (email: String, password: String, fullName: String, initialRole: ActiveRole) -> Unit,
    onDismissFeedback: () -> Unit
) {
    var isSignUp by rememberSaveable { mutableStateOf(false) }
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var fullName by rememberSaveable { mutableStateOf("") }
    var roleIntent by rememberSaveable { mutableStateOf(ActiveRole.CUSTOMER) }
    var localErrorRes by rememberSaveable { mutableStateOf<Int?>(null) }

    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_ergo_editorial)
    } else null

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            ErgoTopBar(
                title = stringResource(R.string.auth_title),
                locale = locale,
                onToggleLocale = onToggleLocale,
                showStagingBadge = true
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                AsyncImage(
                    model = R.drawable.img_ergo_editorial,
                    contentDescription = stringResource(R.string.brand_tagline),
                    placeholder = previewPainter,
                    error = previewPainter,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 7.5f)
                        .clip(MaterialTheme.shapes.medium)
                )

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = if (isSignUp) {
                            stringResource(R.string.auth_heading_signup)
                        } else {
                            stringResource(R.string.auth_heading_signin)
                        },
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.brand_tagline),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Segmented Auth Mode Switch
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AuthTabButton(
                        label = stringResource(R.string.auth_tab_signin),
                        selected = !isSignUp,
                        onClick = {
                            isSignUp = false
                            localErrorRes = null
                            onDismissFeedback()
                        },
                        modifier = Modifier.weight(1f).testTag("auth_tab_signin")
                    )
                    AuthTabButton(
                        label = stringResource(R.string.auth_tab_signup),
                        selected = isSignUp,
                        onClick = {
                            isSignUp = true
                            localErrorRes = null
                            onDismissFeedback()
                        },
                        modifier = Modifier.weight(1f).testTag("auth_tab_signup")
                    )
                }

                val activeErrorText = when {
                    localErrorRes != null -> stringResource(localErrorRes!!)
                    errorRes != null -> {
                        val base = stringResource(errorRes)
                        if (!errorDetail.isNullOrBlank() && errorDetail != base) "$base ($errorDetail)" else base
                    }
                    else -> null
                }
                if (activeErrorText != null) {
                    InlineNoticeBanner(
                        message = activeErrorText,
                        isError = true,
                        onDismiss = {
                            localErrorRes = null
                            onDismissFeedback()
                        }
                    )
                } else if (infoRes != null) {
                    InlineNoticeBanner(
                        message = stringResource(infoRes),
                        isError = false,
                        onDismiss = onDismissFeedback
                    )
                }

                ErgoHairlineCard {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (isSignUp) {
                            OutlinedTextField(
                                value = fullName,
                                onValueChange = { fullName = it; localErrorRes = null },
                                label = { Text(stringResource(R.string.auth_full_name)) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("auth_name_input"),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next)
                            )
                        }

                        OutlinedTextField(
                            value = email,
                            onValueChange = { email = it; localErrorRes = null },
                            label = { Text(stringResource(R.string.auth_email)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("auth_email_input"),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Email,
                                imeAction = ImeAction.Next
                            )
                        )

                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it; localErrorRes = null },
                            label = { Text(stringResource(R.string.auth_password)) },
                            supportingText = if (isSignUp) {
                                { Text(stringResource(R.string.auth_password_hint)) }
                            } else null,
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth().testTag("auth_password_input"),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Done
                            )
                        )

                        if (isSignUp) {
                            Text(
                                text = stringResource(R.string.auth_role_intent_label),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = roleIntent == ActiveRole.CUSTOMER,
                                    onClick = { roleIntent = ActiveRole.CUSTOMER },
                                    label = {
                                        Text(
                                            text = stringResource(R.string.role_customer),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    ),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                                FilterChip(
                                    selected = roleIntent == ActiveRole.PROVIDER,
                                    onClick = { roleIntent = ActiveRole.PROVIDER },
                                    label = {
                                        Text(
                                            text = stringResource(R.string.role_provider),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    ),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }

                        Button(
                            onClick = {
                                val trimmedEmail = email.trim()
                                val emailValid = trimmedEmail.contains("@") && trimmedEmail.contains(".")
                                when {
                                    isSignUp && fullName.trim().length < 2 ->
                                        localErrorRes = R.string.auth_error_name_required
                                    !emailValid ->
                                        localErrorRes = R.string.auth_error_email_invalid
                                    password.length < 8 ->
                                        localErrorRes = R.string.auth_error_password_short
                                    isSignUp ->
                                        onSignUp(trimmedEmail, password, fullName.trim(), roleIntent)
                                    else ->
                                        onSignIn(trimmedEmail, password)
                                }
                            },
                            enabled = !isBusy,
                            shape = MaterialTheme.shapes.small,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 50.dp)
                                .testTag("auth_submit_button")
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                            Text(
                                text = if (isSignUp) {
                                    stringResource(R.string.auth_submit_signup)
                                } else {
                                    stringResource(R.string.auth_submit_signin)
                                },
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }

                Text(
                    text = stringResource(R.string.auth_staging_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun AuthTabButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp),
        shape = MaterialTheme.shapes.small,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
