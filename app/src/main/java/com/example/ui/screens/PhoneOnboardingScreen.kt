package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

data class CountryDialCode(
    val isoCode: String,
    val arabicName: String,
    val dialCode: String,
)

private val SupportedCountryCodes = listOf(
    CountryDialCode("EG", "مصر", "+20"),
    CountryDialCode("SA", "السعودية", "+966"),
    CountryDialCode("AE", "الإمارات", "+971"),
    CountryDialCode("KW", "الكويت", "+965"),
    CountryDialCode("QA", "قطر", "+974"),
    CountryDialCode("BH", "البحرين", "+973"),
    CountryDialCode("OM", "عُمان", "+968"),
    CountryDialCode("JO", "الأردن", "+962"),
    CountryDialCode("LB", "لبنان", "+961"),
    CountryDialCode("IQ", "العراق", "+964"),
    CountryDialCode("SY", "سوريا", "+963"),
    CountryDialCode("PS", "فلسطين", "+970"),
    CountryDialCode("MA", "المغرب", "+212"),
    CountryDialCode("DZ", "الجزائر", "+213"),
    CountryDialCode("TN", "تونس", "+216"),
    CountryDialCode("LY", "ليبيا", "+218"),
    CountryDialCode("SD", "السودان", "+249"),
    CountryDialCode("YE", "اليمن", "+967"),
    CountryDialCode("TR", "تركيا", "+90"),
    CountryDialCode("GB", "المملكة المتحدة", "+44"),
    CountryDialCode("US", "الولايات المتحدة", "+1"),
)

internal fun normalizePhoneToE164(rawInput: String, defaultDialCode: String): String? {
    val asciiDigitsInput = buildString {
        rawInput.trim().forEach { ch ->
            when (ch) {
                in '٠'..'٩' -> append('0' + (ch - '٠'))
                in '۰'..'۹' -> append('0' + (ch - '۰'))
                else -> append(ch)
            }
        }
    }
    val compact = asciiDigitsInput.replace(Regex("[\\s\\-().]"), "")
    if (compact.isBlank()) return null

    val candidate = when {
        compact.startsWith("+") -> "+" + compact.drop(1).filter { it.isDigit() }
        compact.startsWith("00") -> "+" + compact.drop(2).filter { it.isDigit() }
        else -> {
            val national = compact.filter { it.isDigit() }.trimStart('0')
            if (national.isEmpty()) return null
            val cleanCode = "+" + defaultDialCode.filter { it.isDigit() }
            "$cleanCode$national"
        }
    }

    return if (candidate.length <= 25 && candidate.matches(Regex("^\\+[1-9]\\d{6,14}$"))) {
        candidate
    } else {
        null
    }
}

@Composable
fun PhoneOnboardingScreen(
    isBusy: Boolean,
    errorMessage: String?,
    onSavePhoneNumber: (String) -> Unit,
    onSkip: () -> Unit,
) {
    var selectedCountry by remember { mutableStateOf(SupportedCountryCodes.first()) }
    var countryMenuExpanded by remember { mutableStateOf(false) }
    var phoneInput by remember { mutableStateOf("") }
    var localError by remember { mutableStateOf<String?>(null) }

    val formattedE164 = remember(phoneInput, selectedCountry) {
        normalizePhoneToE164(phoneInput, selectedCountry.dialCode)
    }

    fun submit() {
        val e164 = normalizePhoneToE164(phoneInput, selectedCountry.dialCode)
        if (e164 == null) {
            localError = "يرجى إدخال رقم هاتف صحيح (مثال: 01012345678)"
        } else {
            localError = null
            onSavePhoneNumber(e164)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f),
                        MaterialTheme.colorScheme.background,
                    )
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 540.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.size(76.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.PhoneAndroid,
                        contentDescription = "إضافة رقم الهاتف",
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(38.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = "أضف رقم هاتفك",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "أدخل رقم هاتفك بالصيغة الدولية لحفظه في ملفك الشخصي داخل تواصل، أو يمكنك تخطي هذه الخطوة الآن.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(24.dp))

            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = "رمز الدولة ورقم الهاتف",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box {
                            OutlinedButton(
                                onClick = { countryMenuExpanded = true },
                                enabled = !isBusy,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .height(56.dp)
                                    .minimumInteractiveComponentSize()
                                    .testTag("country_code_selector"),
                            ) {
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    Text(
                                        text = "${selectedCountry.isoCode} ${selectedCountry.dialCode}",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.Filled.ArrowDropDown,
                                    contentDescription = "اختيار رمز الدولة",
                                )
                            }

                            DropdownMenu(
                                expanded = countryMenuExpanded,
                                onDismissRequest = { countryMenuExpanded = false },
                            ) {
                                SupportedCountryCodes.forEach { country ->
                                    DropdownMenuItem(
                                        text = {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Text(country.arabicName)
                                                Spacer(modifier = Modifier.width(12.dp))
                                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                                    Text(
                                                        text = country.dialCode,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.primary,
                                                    )
                                                }
                                            }
                                        },
                                        onClick = {
                                            selectedCountry = country
                                            countryMenuExpanded = false
                                            localError = null
                                        },
                                        modifier = Modifier.testTag("country_option_${country.isoCode}"),
                                    )
                                }
                            }
                        }

                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            OutlinedTextField(
                                value = phoneInput,
                                onValueChange = { next ->
                                    if (next.length <= 20) {
                                        phoneInput = next
                                        localError = null
                                    }
                                },
                                placeholder = { Text("1012345678") },
                                singleLine = true,
                                enabled = !isBusy,
                                shape = RoundedCornerShape(14.dp),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Phone,
                                    imeAction = ImeAction.Done,
                                ),
                                keyboardActions = KeyboardActions(
                                    onDone = { submit() }
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("onboarding_phone_input"),
                            )
                        }
                    }

                    if (formattedE164 != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = "سيُحفظ الرقم بالصيغة:",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(
                                    text = formattedE164,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }

                    val displayedError = localError ?: errorMessage
                    if (!displayedError.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = displayedError,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    Button(
                        onClick = { submit() },
                        enabled = !isBusy && phoneInput.isNotBlank(),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .minimumInteractiveComponentSize()
                            .testTag("save_phone_onboarding_button"),
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Text(
                                text = "حفظ رقم الهاتف",
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    TextButton(
                        onClick = onSkip,
                        enabled = !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .minimumInteractiveComponentSize()
                            .testTag("skip_phone_onboarding_button"),
                    ) {
                        Text(
                            text = "تخطي الآن",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
