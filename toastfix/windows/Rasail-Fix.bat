<# : batch part - runs the rest of this file in PowerShell
@echo off
powershell -NoProfile -ExecutionPolicy Bypass -STA -Command "$f='%~f0'; iex ([IO.File]::ReadAllText($f, [Text.Encoding]::UTF8))"
exit /b
#>
# ======================================================================
#  Rasail-Fix — مدة الرسائل
#  يعيد الرسائل السفلية (Toast) في هاتف أندرويد 10 إلى مدتها الطبيعية
#  عبر adb الرسمي من Google، ويمنح تطبيق «مدة الرسائل» إذن التغيير من الهاتف.
# ======================================================================
$ErrorActionPreference = 'Continue'
Add-Type -AssemblyName System.Windows.Forms
Add-Type -AssemblyName System.Drawing
[Windows.Forms.Application]::EnableVisualStyles()

$here  = Split-Path -Parent $f
$work  = Join-Path $env:LOCALAPPDATA 'RasailFix'
$adb   = Join-Path $work 'platform-tools\adb.exe'
$K1 = 'accessibility_interactive_ui_timeout_ms'
$K2 = 'accessibility_non_interactive_ui_timeout_ms'
$PKG = 'com.maktabati.toastfix'

$brown = [Drawing.Color]::FromArgb(90,62,27); $cream = [Drawing.Color]::FromArgb(243,233,210)
$paper = [Drawing.Color]::FromArgb(251,246,234); $ink = [Drawing.Color]::FromArgb(59,42,20)

$form = New-Object Windows.Forms.Form
$form.Text = 'مدة الرسائل — إصلاح أندرويد'
$form.RightToLeft = 'Yes'; $form.RightToLeftLayout = $true
$form.Size = New-Object Drawing.Size(560, 720); $form.StartPosition = 'CenterScreen'
$form.BackColor = $cream; $form.Font = New-Object Drawing.Font('Segoe UI', 11)

$title = New-Object Windows.Forms.Label
$title.Text = 'إعادة الرسائل السفلية في الهاتف إلى مدتها الطبيعية'
$title.Font = New-Object Drawing.Font('Segoe UI', 13, [Drawing.FontStyle]::Bold)
$title.ForeColor = $brown; $title.AutoSize = $false
$title.SetBounds(16, 12, 512, 32)
$form.Controls.Add($title)

$log = New-Object Windows.Forms.TextBox
$log.Multiline = $true; $log.ReadOnly = $true; $log.ScrollBars = 'Vertical'
$log.BackColor = $paper; $log.ForeColor = $ink
$log.SetBounds(16, 440, 512, 220)
$form.Controls.Add($log)

function Say([string]$s) { $log.AppendText($s + "`r`n"); [Windows.Forms.Application]::DoEvents() }

function Ensure-Adb {
    if (Test-Path $adb) { return $true }
    Say 'أنزّل أداة adb الرسمية من Google (مرة واحدة فقط)…'
    try {
        New-Item -ItemType Directory -Force -Path $work | Out-Null
        [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
        $zip = Join-Path $work 'pt.zip'
        Invoke-WebRequest -UseBasicParsing 'https://dl.google.com/android/repository/platform-tools-latest-windows.zip' -OutFile $zip
        Expand-Archive -Force $zip $work
        Remove-Item $zip -ErrorAction SilentlyContinue
    } catch { Say ('تعذّر التنزيل: ' + $_.Exception.Message); return $false }
    if (Test-Path $adb) { Say 'تم ✓'; return $true }
    Say 'لم أجد adb بعد التنزيل.'; return $false
}

function Adb([string[]]$a) {
    $out = & $adb @a 2>&1 | Out-String
    return $out.Trim()
}

function Phone-Ready {
    if (-not (Ensure-Adb)) { return $false }
    Adb @('start-server') | Out-Null
    $d = Adb @('devices')
    $lines = $d -split "`n" | Where-Object { $_ -match "`t" }
    if ($lines.Count -eq 0) {
        Say '⛔ لا أرى الهاتف. افعل هذا ثم اضغط الزر مرة أخرى:'
        Say '١) صل الهاتف بالحاسوب بكابل USB، واختر في الهاتف «Dateien übertragen».'
        Say '٢) فعّل خيارات المطوّر: Einstellungen ← Telefoninfo ← اضغط «Build-Nummer» ٧ مرات.'
        Say '٣) Einstellungen ← System & Aktualisierungen ← Entwickleroptionen ← فعّل «USB-Debugging».'
        Say '٤) إن بقي لا يظهر: ثبّت HiSuite من موقع هواوي (فيه تعريف الهاتف للحاسوب).'
        return $false
    }
    if ($d -match 'unauthorized') { Say '⚠ انظر إلى شاشة الهاتف: اضغط «Zulassen» على سؤال USB-Debugging، ثم أعد المحاولة.'; return $false }
    return $true
}

function Show-State {
    $a = Adb @('shell','settings','get','secure',$K1)
    $b = Adb @('shell','settings','get','secure',$K2)
    Say ('الآن: وقت اتخاذ الإجراء = ' + (Fmt $a) + ' ، وقت القراءة = ' + (Fmt $b))
}

function Fmt([string]$v) {
    if ($v -eq 'null' -or $v -eq '' -or $v -eq '0') { return 'افتراضي (طبيعي)' }
    try { return ([int]$v / 1000).ToString() + ' ثانية' } catch { return $v }
}

function Set-Timeout([int]$ms) {
    if (-not (Phone-Ready)) { return }
    Adb @('shell','settings','put','secure',$K1,"$ms") | Out-Null
    Adb @('shell','settings','put','secure',$K2,"$ms") | Out-Null
    if ($ms -eq 0) { Say '✓ عادت الرسائل إلى مدتها الطبيعية في كل التطبيقات.' } else { Say ('✓ ضُبطت المدة: ' + ($ms/1000) + ' ثانية') }
    Show-State
}

function Grant-App {
    if (-not (Phone-Ready)) { return }
    $apk = Get-ChildItem -Path $here -Filter '*.apk' -ErrorAction SilentlyContinue | Where-Object { $_.Name -match 'Rasail|Muddat|toastfix|مدة' } | Select-Object -First 1
    $has = Adb @('shell','pm','list','packages',$PKG)
    if ($has -notmatch $PKG) {
        if ($apk) { Say ('أثبّت ' + $apk.Name + ' …'); Say (Adb @('install','-r',$apk.FullName)) }
        else { Say '⛔ تطبيق «مدة الرسائل» غير مثبت في الهاتف. ثبّته أولًا أو ضع ملفه APK بجانب هذا الملف.'; return }
    }
    $r = Adb @('shell','pm','grant',$PKG,'android.permission.WRITE_SECURE_SETTINGS')
    if ($r) { Say $r } else { Say '✓ مُنح الإذن. صار تطبيق «مدة الرسائل» يغيّر المدة بلمسة من الهاتف، دون حاسوب بعد اليوم.' }
}

function Add-Button([string]$text, [int]$y, [scriptblock]$act, [bool]$main) {
    $b = New-Object Windows.Forms.Button
    $b.Text = $text; $b.SetBounds(16, $y, 512, 50); $b.FlatStyle = 'Flat'
    if ($main) { $b.BackColor = $brown; $b.ForeColor = $cream } else { $b.BackColor = $paper; $b.ForeColor = $brown }
    $b.FlatAppearance.BorderColor = $brown
    $b.Tag = $act
    $b.Add_Click({ param($sender, $e) $form.UseWaitCursor = $true; try { & $sender.Tag } finally { $form.UseWaitCursor = $false } })
    $form.Controls.Add($b)
}

Add-Button 'إيقاف الإطالة نهائيًّا (الرسائل بمدتها الطبيعية)' 56  { Set-Timeout 0 } $true
Add-Button 'تقليل: 10 ثوانٍ'                                   114 { Set-Timeout 10000 } $false
Add-Button 'إطالة: 30 ثانية'                                    172 { Set-Timeout 30000 } $false
Add-Button 'منح الإذن لتطبيق «مدة الرسائل» (مرة واحدة)'         230 { Grant-App } $false
Add-Button 'فحص الهاتف وعرض الضبط الحالي'                      288 { if (Phone-Ready) { Say ('الهاتف متصل ✓  ' + (Adb @('shell','getprop','ro.product.model'))); Show-State } } $false

$hint = New-Object Windows.Forms.Label
$hint.Text = 'يحتاج مرة واحدة: كابل USB وتفعيل «USB-Debugging» في الهاتف. الضبط يبقى بعد إطفاء الهاتف. adb أداة Google الرسمية، تُنزَّل تلقائيًّا.'
$hint.ForeColor = $ink; $hint.SetBounds(16, 346, 512, 86)
$form.Controls.Add($hint)

$form.Add_Shown({ Say 'اضغط الزر الأول. إن لم يكن الهاتف جاهزًا سأقول لك ماذا تفعل.' })
[void]$form.ShowDialog()
