package com.example.frontdesk.model

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val timeFormat = DateTimeFormatter.ofPattern("d MMM, HH:mm", Locale.ENGLISH)
private val dateFormat = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

fun formatTime(millis: Long): String = timeFormat.format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))

fun formatDate(millis: Long): String = dateFormat.format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))

// 45000 -> "45,000 KZT"
fun formatKzt(amount: Int): String = String.format(Locale.US, "%,d KZT", amount)

// Small values (less than 1) get more decimals so they don't show as 0.00
fun formatMoney(value: Double): String =
    if (value >= 1) String.format(Locale.US, "%,.2f", value) else String.format(Locale.US, "%.4f", value)

private val dayFormat = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)

fun formatDay(date: LocalDate): String = dayFormat.format(date)

// 45000 -> "45,000"
fun formatNumber(value: Int): String = String.format(Locale.US, "%,d", value)
