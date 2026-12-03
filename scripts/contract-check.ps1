<#
.SYNOPSIS
    Живая проверка API сервера по контракту openapi.yaml.

.DESCRIPTION
    Сценарии повторяют правила задания: коды сотрудника, фильтр статуса, создание, дубликаты,
    границы интервалов, отмена, решение охраны, форматы ошибок и дат.
    Скрипт идемпотентен: данные каждого прогона уникальны (телефон и время), поэтому его можно
    запускать многократно на одной базе.

.EXAMPLE
    powershell -ExecutionPolicy Bypass -File scripts/contract-check.ps1 -BaseUrl http://localhost:8080 -AdminKey local-admin-key
#>
param(
    [string]$BaseUrl = "http://localhost:8080",
    [string]$AdminKey = "local-admin-key",
    [string]$Code = "1111",
    [string]$OtherCode = "2222"
)

$ErrorActionPreference = 'Stop'
$script:Passed = 0
$script:Failed = 0

function Invoke-Api {
    param(
        [string]$Method,
        [string]$Path,
        [string]$Body = $null,
        [hashtable]$Headers = @{}
    )
    $params = @{
        Uri         = "$BaseUrl$Path"
        Method      = $Method
        UseBasicParsing = $true
        Headers     = $Headers
        TimeoutSec  = 20
    }
    if ($null -ne $Body -and $Body.Length -gt 0) {
        $params.Body = [System.Text.Encoding]::UTF8.GetBytes($Body)
        $params.ContentType = 'application/json; charset=utf-8'
    }
    try {
        $response = Invoke-WebRequest @params
        $bytes = $response.RawContentStream.ToArray()
        return @{ Status = [int]$response.StatusCode; Body = [System.Text.Encoding]::UTF8.GetString($bytes) }
    } catch [System.Net.WebException] {
        $raw = $_.Exception.Response
        if ($null -eq $raw) { throw }
        $stream = $raw.GetResponseStream()
        $buffer = New-Object System.IO.MemoryStream
        $stream.CopyTo($buffer)
        $text = [System.Text.Encoding]::UTF8.GetString($buffer.ToArray())
        return @{ Status = [int]$raw.StatusCode; Body = $text }
    }
}

function Assert-Check {
    param(
        [string]$Name,
        [hashtable]$Result,
        [int]$ExpectedStatus,
        [scriptblock]$Verify = $null
    )
    $problems = @()
    if ($Result.Status -ne $ExpectedStatus) {
        $problems += "код $($Result.Status) вместо $ExpectedStatus"
    }
    if ($null -ne $Verify) {
        $json = $null
        try { $json = $Result.Body | ConvertFrom-Json } catch { $problems += "тело не JSON: $($Result.Body)" }
        if ($null -ne $json) {
            $check = & $Verify $json
            if ($check) { $problems += $check }
        }
    }
    if ($problems.Count -eq 0) {
        $script:Passed++
        Write-Host ("OK   " + $Name) -ForegroundColor Green
    } else {
        $script:Failed++
        Write-Host ("FAIL " + $Name + " -> " + ($problems -join '; ') + " | body: " + $Result.Body) -ForegroundColor Red
    }
}

function Get-Id {
    param([hashtable]$Result)
    try { return [long](($Result.Body | ConvertFrom-Json).id) } catch { return [long]0 }
}

# Данные прогона уникальны: телефон и время не совпадают с прошлыми запусками.
$runPhone = "+7" + (Get-Random -Minimum 1000000000 -Maximum 9999999999)
$otherPhone = "+7" + (Get-Random -Minimum 1000000000 -Maximum 9999999999)
$thirdPhone = "+7" + (Get-Random -Minimum 1000000000 -Maximum 9999999999)
$fourthPhone = "+7" + (Get-Random -Minimum 1000000000 -Maximum 9999999999)
$day = (Get-Date).Date.AddDays(1).ToString('yyyy-MM-dd')
$nextDay = (Get-Date).Date.AddDays(2).ToString('yyyy-MM-dd')
$from = "$day" + "T10:00:00"
$to = "$day" + "T11:00:00"
$touch = "$day" + "T11:00:00"
$touchTo = "$day" + "T12:00:00"

Write-Host "=== Проверка контракта: $BaseUrl ===" -ForegroundColor Cyan

# --- Профиль сотрудника -------------------------------------------------------
Assert-Check "профиль известного сотрудника" (Invoke-Api GET "/api/$Code/auth") 200 {
    param($j) if ($j.name -ne 'Иванов Иван Иванович') { "неверное имя: $($j.name)" }
}
Assert-Check "неверный формат кода" (Invoke-Api GET "/api/11/auth") 400 {
    param($j) if ($j.error -ne 'Invalid code format') { "неверный текст: $($j.error)" }
}
Assert-Check "неизвестный код" (Invoke-Api GET "/api/9999/auth") 401 {
    param($j) if ($j.error -ne 'Unauthorized') { "неверный текст: $($j.error)" }
}

# --- Список -------------------------------------------------------------------
Assert-Check "список своих заявок" (Invoke-Api GET "/api/$Code/requests") 200 {
    param($j) if ($j -isnot [array]) { "ожидался массив" }
}
Assert-Check "список с фильтром PENDING" (Invoke-Api GET "/api/$Code/requests?status=PENDING") 200 {
    param($j) foreach ($i in $j) { if ($i.status -ne 'PENDING') { "в выдаче чужой статус: $($i.status)" } }
}
Assert-Check "пустой фильтр статуса" (Invoke-Api GET "/api/$Code/requests?status=") 400 {
    param($j) if ($j.error -ne 'Invalid status') { "неверный текст: $($j.error)" }
}
Assert-Check "статус в другом регистре" (Invoke-Api GET "/api/$Code/requests?status=pending") 400 {
    param($j) if ($j.error -ne 'Invalid status') { "неверный текст: $($j.error)" }
}
Assert-Check "статус с пробелом" (Invoke-Api GET "/api/$Code/requests?status=%20PENDING") 400 {
    param($j) if ($j.error -ne 'Invalid status') { "неверный текст: $($j.error)" }
}
Assert-Check "список при неверном коде" (Invoke-Api GET "/api/11/requests") 400 {
    param($j) if ($j.error -ne 'Invalid code format') { "неверный текст: $($j.error)" }
}
Assert-Check "список при неизвестном коде" (Invoke-Api GET "/api/9999/requests") 401 {
    param($j) if ($j.error -ne 'Unauthorized') { "неверный текст: $($j.error)" }
}

# --- Чужая и отсутствующая заявка ---------------------------------------------
Assert-Check "чужая заявка" (Invoke-Api GET "/api/$OtherCode/requests/1") 404 {
    param($j) if ($j.error -ne 'Request not found') { "неверный текст: $($j.error)" }
}
Assert-Check "отсутствующая заявка" (Invoke-Api GET "/api/$Code/requests/999999") 404 {
    param($j) if ($j.error -ne 'Request not found') { "неверный текст: $($j.error)" }
}

# --- Создание -----------------------------------------------------------------
$bodyA = "{""fullName"":""Сидоров Пётр Ильич"",""phone"":""$runPhone"",""organization"":""ООО НТО"",""purpose"":""Встреча с сотрудником"",""validFrom"":""$from"",""validTo"":""$to""}"
$created = Invoke-Api POST "/api/$Code/requests" $bodyA
Assert-Check "создание заявки" $created 201 {
    param($j)
    if ($j.status -ne 'PENDING') { "неверный статус: $($j.status)" }
    if ($null -ne $j.comment) { "comment должен быть null" }
    if ($j.organization -ne 'ООО НТО') { "неверная организация: $($j.organization)" }
    if ($j.validFrom -notmatch '^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}$') { "неверный формат validFrom: $($j.validFrom)" }
    if ($j.createdAt -notmatch '^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}$') { "неверный формат createdAt: $($j.createdAt)" }
    if ($j.createdAt -ne $j.updatedAt) { "createdAt и updatedAt должны совпадать" }
}
$idA = Get-Id $created

$badBody = "{""fullName"":""Ива"",""phone"":""8999"",""organization"":""$('о' * 151)"",""purpose"":""вст"",""validFrom"":""14.10.2026"",""validTo"":""2026-13-45T99:00:00""}"
Assert-Check "ошибки всех полей сразу" (Invoke-Api POST "/api/$Code/requests" $badBody) 400 {
    param($j)
    if ($null -eq $j.errors) { "нет объекта errors" }
    else {
        foreach ($f in @('fullName','phone','organization','purpose','validFrom','validTo')) {
            if (-not $j.errors.PSObject.Properties.Name.Contains($f)) { "нет поля $f" }
        }
    }
}
Assert-Check "нестроковое значение поля" (Invoke-Api POST "/api/$Code/requests" ('{"fullName":12345,"phone":"+79991234567","purpose":"Встреча с сотрудником","validFrom":"' + $from + '"}')) 400 {
    param($j) if ($j.error -ne 'Invalid request body') { "неверный текст: $($j.error)" }
}
Assert-Check "некорректный JSON" (Invoke-Api POST "/api/$Code/requests" '{"fullName":') 400 {
    param($j) if ($j.error -ne 'Invalid request body') { "неверный текст: $($j.error)" }
}
Assert-Check "неизвестный код при создании" (Invoke-Api POST "/api/9999/requests" $bodyA) 401 {
    param($j) if ($j.error -ne 'Unauthorized') { "неверный текст: $($j.error)" }
}
Assert-Check "неверный формат кода при создании" (Invoke-Api POST "/api/11/requests" $bodyA) 400 {
    param($j) if ($j.error -ne 'Invalid code format') { "неверный текст: $($j.error)" }
}
Assert-Check "дубликат" (Invoke-Api POST "/api/$Code/requests" $bodyA) 409 {
    param($j) if ($j.error -ne 'Duplicate request') { "неверный текст: $($j.error)" }
}
$touchBody = "{""fullName"":""Сидоров Пётр Ильич"",""phone"":""$runPhone"",""purpose"":""Встреча с сотрудником"",""validFrom"":""$touch"",""validTo"":""$touchTo""}"
Assert-Check "соприкосновение границ не считается дубликатом" (Invoke-Api POST "/api/$Code/requests" $touchBody) 201 {
    param($j) if ($j.status -ne 'PENDING') { "неверный статус: $($j.status)" }
}
$pastBody = "{""fullName"":""Сидоров Пётр Ильич"",""phone"":""$runPhone"",""purpose"":""Встреча с сотрудником"",""validFrom"":""2020-01-01T10:00:00"",""validTo"":""2020-01-01T11:00:00""}"
Assert-Check "начало в прошлом" (Invoke-Api POST "/api/$Code/requests" $pastBody) 400 {
    param($j) if ($null -eq $j.errors) { "нет объекта errors: $($j.error)" } elseif (-not $j.errors.PSObject.Properties.Name.Contains('validFrom')) { "нет ошибки validFrom" }
}
$nextDayBody = "{""fullName"":""Сидоров Пётр Ильич"",""phone"":""$runPhone"",""purpose"":""Встреча с сотрудником"",""validFrom"":""$from"",""validTo"":""$nextDay" + "T12:00:00""}"
Assert-Check "окончание в другой день" (Invoke-Api POST "/api/$Code/requests" $nextDayBody) 400 {
    param($j) if ($null -eq $j.errors) { "нет объекта errors: $($j.error)" } elseif (-not $j.errors.PSObject.Properties.Name.Contains('validTo')) { "нет ошибки validTo" }
}
$emptyOrg = "{""fullName"":""Сидоров Пётр Ильич"",""phone"":""$fourthPhone"",""organization"":"""",""purpose"":""Встреча с сотрудником"",""validFrom"":""$from"",""validTo"":""$to""}"
Assert-Check "пустая организация сохраняется как null" (Invoke-Api POST "/api/$Code/requests" $emptyOrg) 201 {
    param($j) if ($null -ne $j.organization) { "organization должен быть null: $($j.organization)" }
}

# --- Детали и отмена ----------------------------------------------------------
Assert-Check "детали своей заявки" (Invoke-Api GET "/api/$Code/requests/$idA") 200 {
    param($j) if ($j.status -ne 'PENDING') { "неверный статус: $($j.status)" } elseif ($j.id -ne $idA) { "неверный id" }
}
Assert-Check "отмена своей заявки" (Invoke-Api POST "/api/$Code/requests/$idA/cancel") 200 {
    param($j) if ($j.status -ne 'CANCELLED') { "неверный статус: $($j.status)" }
}
Assert-Check "повторная отмена" (Invoke-Api POST "/api/$Code/requests/$idA/cancel") 409 {
    param($j) if ($j.error -ne 'Invalid status transition') { "неверный текст: $($j.error)" }
}
Assert-Check "отмена чужой заявки" (Invoke-Api POST "/api/$OtherCode/requests/$idA/cancel") 404 {
    param($j) if ($j.error -ne 'Request not found') { "неверный текст: $($j.error)" }
}

# --- Охрана -------------------------------------------------------------------
$adminHeaders = @{ 'X-Admin-Key' = $AdminKey }
Assert-Check "решение без ключа" (Invoke-Api PATCH "/api/admin/requests/$idA" '{"status":"APPROVED"}') 403 {
    param($j) if ($j.error -ne 'Forbidden') { "неверный текст: $($j.error)" }
}
Assert-Check "решение с неверным ключом" (Invoke-Api PATCH "/api/admin/requests/$idA" '{"status":"APPROVED"}' @{ 'X-Admin-Key' = 'wrong' }) 403 {
    param($j) if ($j.error -ne 'Forbidden') { "неверный текст: $($j.error)" }
}
Assert-Check "отсутствующая заявка у охраны" (Invoke-Api PATCH "/api/admin/requests/999999" '{"status":"APPROVED"}' $adminHeaders) 404 {
    param($j) if ($j.error -ne 'Request not found') { "неверный текст: $($j.error)" }
}
Assert-Check "недопустимый целевой статус" (Invoke-Api PATCH "/api/admin/requests/$idA" '{"status":"CANCELLED"}' $adminHeaders) 400 {
    param($j) if (-not $j.errors.PSObject.Properties.Name.Contains('status')) { "нет ошибки status" }
}
Assert-Check "некорректное тело решения" (Invoke-Api PATCH "/api/admin/requests/$idA" '{"status":' $adminHeaders) 400 {
    param($j) if ($j.error -ne 'Invalid request body') { "неверный текст: $($j.error)" }
}

$bodyB = "{""fullName"":""Гость Второй"",""phone"":""$otherPhone"",""purpose"":""Встреча с сотрудником"",""validFrom"":""$from"",""validTo"":""$to""}"
$createdB = Invoke-Api POST "/api/$Code/requests" $bodyB
Assert-Check "создание заявки для одобрения" $createdB 201 {
    param($j) if ($j.status -ne 'PENDING') { "неверный статус: $($j.status)" }
}
$idB = Get-Id $createdB
Assert-Check "одобрение охраны игнорирует комментарий" (Invoke-Api PATCH "/api/admin/requests/$idB" '{"status":"APPROVED","comment":"irrelevant"}' $adminHeaders) 200 {
    param($j) if ($j.status -ne 'APPROVED') { "неверный статус: $($j.status)" } elseif ($null -ne $j.comment) { "comment должен быть null: $($j.comment)" }
}
Assert-Check "повторное одобрение" (Invoke-Api PATCH "/api/admin/requests/$idB" '{"status":"APPROVED"}' $adminHeaders) 409 {
    param($j) if ($j.error -ne 'Invalid status transition') { "неверный текст: $($j.error)" }
}
Assert-Check "отмена одобренной заявки" (Invoke-Api POST "/api/$Code/requests/$idB/cancel") 409 {
    param($j) if ($j.error -ne 'Invalid status transition') { "неверный текст: $($j.error)" }
}

$bodyC = "{""fullName"":""Гость Третий"",""phone"":""$thirdPhone"",""purpose"":""Встреча с сотрудником"",""validFrom"":""$from"",""validTo"":""$to""}"
$createdC = Invoke-Api POST "/api/$Code/requests" $bodyC
Assert-Check "создание заявки для отклонения" $createdC 201 {
    param($j) if ($j.status -ne 'PENDING') { "неверный статус: $($j.status)" }
}
$idC = Get-Id $createdC
Assert-Check "отклонение без комментария" (Invoke-Api PATCH "/api/admin/requests/$idC" '{"status":"REJECTED"}' $adminHeaders) 400 {
    param($j) if (-not $j.errors.PSObject.Properties.Name.Contains('comment')) { "нет ошибки comment" }
}
Assert-Check "отклонение с комментарием" (Invoke-Api PATCH "/api/admin/requests/$idC" '{"status":"REJECTED","comment":"Сотрудник отсутствует"}' $adminHeaders) 200 {
    param($j) if ($j.status -ne 'REJECTED') { "неверный статус: $($j.status)" } elseif ($j.comment -ne 'Сотрудник отсутствует') { "неверный комментарий: $($j.comment)" }
}
Assert-Check "повторное отклонение" (Invoke-Api PATCH "/api/admin/requests/$idC" '{"status":"APPROVED"}' $adminHeaders) 409 {
    param($j) if ($j.error -ne 'Invalid status transition') { "неверный текст: $($j.error)" }
}

# --- Порядок сортировки списка -------------------------------------------------
Assert-Check "список отсортирован по validFrom" (Invoke-Api GET "/api/$Code/requests") 200 {
    param($j)
    $previous = $null
    foreach ($i in $j) {
        if ($null -ne $previous) {
            if ($i.validFrom -lt $previous.validFrom) { "порядок нарушен: $($i.validFrom) < $previous.validFrom" }
        }
        $previous = $i
    }
}

Write-Host ""
Write-Host ("Итого: успешно " + $script:Passed + ", ошибок " + $script:Failed) -ForegroundColor Cyan
if ($script:Failed -gt 0) { exit 1 }
