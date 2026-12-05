# Lance l'application sur un telephone branche en USB.
#
# Les tunnels adb ne survivent ni a un debranchement, ni a un redemarrage d'adb, ni
# toujours a une mise en veille du telephone. Quand ils tombent, l'application affiche
# « Pas de connexion » alors que le serveur tourne parfaitement : rien ne distingue ce cas
# d'un vrai probleme de reseau. Ce script les repose a chaque lancement.
#
#   .\scripts\run-device.ps1              un seul telephone branche
#   .\scripts\run-device.ps1 -d all       tous les telephones branches a la fois
#   .\scripts\run-device.ps1 -d <id>      un telephone precis (voir : flutter devices)
#
# Avec plusieurs telephones, chacun recoit ses propres tunnels : un tunnel adb appartient
# a un appareil, et « adb reverse » sans appareil precis echoue des qu'il y en a deux.

$ErrorActionPreference = 'Stop'

$api     = 8080   # API GraphQL
$storage = 8333   # Stockage S3 : l'envoi des videos y va DIRECTEMENT, sans passer par l'API
$rtmp    = 1935   # Directs : l'hote pousse son flux vers MediaMTX
$hls     = 8888   # Directs : les spectateurs lisent chez MediaMTX
$ports   = @($api, $storage, $rtmp, $hls)

Write-Host "1. Appareil connecte ?" -ForegroundColor Cyan
function Get-Appareils {
    (adb devices) | Select-String -Pattern "^(\S+)\tdevice$" | ForEach-Object { $_.Matches[0].Groups[1].Value }
}
$appareils = @(Get-Appareils)
if (-not $appareils) {
    Write-Host "   Aucun telephone detecte. Branchez-le et autorisez le debogage USB." -ForegroundColor Red
    exit 1
}
Write-Host "   OK : $($appareils.Count) appareil(s) : $($appareils -join ', ')" -ForegroundColor Green
if ($appareils.Count -gt 1 -and -not ($args -contains '-d')) {
    Write-Host "   Plusieurs appareils : ajoutez -d all (tous) ou -d <id> (un seul)." -ForegroundColor Yellow
}

Write-Host "2. Le serveur repond-il ?" -ForegroundColor Cyan
try {
    $reponse = Invoke-WebRequest -Uri "http://localhost:$api/graphql" -Method Post `
        -ContentType 'application/json' -Body '{"query":"{__typename}"}' `
        -TimeoutSec 5 -UseBasicParsing
    Write-Host "   OK : HTTP $($reponse.StatusCode)" -ForegroundColor Green
} catch {
    Write-Host "   Le backend ne repond pas sur le port $api." -ForegroundColor Red
    Write-Host "   Lancez-le : cd ..\plateforme-video\plateforme-video ; mvn spring-boot:run -Dspring-boot.run.profiles=dev" -ForegroundColor Yellow
    exit 1
}

Write-Host "3. Le stockage repond-il ?" -ForegroundColor Cyan
try {
    Invoke-WebRequest -Uri "http://localhost:$storage/" -TimeoutSec 5 -UseBasicParsing | Out-Null
    Write-Host "   OK" -ForegroundColor Green
} catch {
    # Un 403 est la bonne reponse : le stockage refuse une requete non signee.
    if ($_.Exception.Response -and $_.Exception.Response.StatusCode.value__ -eq 403) {
        Write-Host "   OK (403 attendu sans signature)" -ForegroundColor Green
    } else {
        Write-Host "   Le stockage ne repond pas sur le port $storage." -ForegroundColor Yellow
        Write-Host "   Lancez-le : cd ..\plateforme-video\plateforme-video ; docker compose up -d" -ForegroundColor Yellow
        Write-Host "   La connexion et le fil fonctionneront, mais pas la publication de videos." -ForegroundColor Yellow
    }
}

Write-Host "4. Le serveur de diffusion (directs) repond-il ?" -ForegroundColor Cyan
$diffusion = Test-NetConnection -ComputerName localhost -Port $rtmp -InformationLevel Quiet -WarningAction SilentlyContinue
if ($diffusion) {
    Write-Host "   OK" -ForegroundColor Green
} else {
    Write-Host "   MediaMTX ne repond pas sur le port $rtmp." -ForegroundColor Yellow
    Write-Host "   Lancez-le : cd ..\plateforme-video\plateforme-video ; docker compose up -d" -ForegroundColor Yellow
    Write-Host "   Tout le reste fonctionnera, sauf les directs." -ForegroundColor Yellow
}

Write-Host "5. Tunnels USB" -ForegroundColor Cyan
foreach ($appareil in $appareils) {
    foreach ($port in $ports) { adb -s $appareil reverse tcp:$port tcp:$port | Out-Null }
    Write-Host "   $appareil : $((adb -s $appareil reverse --list | Measure-Object).Count) tunnel(s)" -ForegroundColor Green
}

# Un tunnel adb ne survit ni a un redemarrage d'adb, ni a un debranchement, ni toujours a
# une mise en veille du telephone. Quand il tombe, l'application affiche « Pas de
# connexion » alors que le serveur repond parfaitement, et rien ne distingue ce cas d'une
# vraie panne reseau.
#
# Ce surveillant les repose des qu'ils manquent. Il tourne tant que flutter run tourne, et
# s'arrete avec lui.
Write-Host "6. Surveillance des tunnels (retablissement automatique)" -ForegroundColor Cyan
$surveillant = Start-Job -ArgumentList (,$ports) -ScriptBlock {
    param($ports)
    while ($true) {
        try {
            # Les appareils du moment : un telephone rebranche retrouve ses tunnels.
            $serials = (adb devices) | Select-String -Pattern "^(\S+)\tdevice$" |
                ForEach-Object { $_.Matches[0].Groups[1].Value }
            foreach ($serial in $serials) {
                $actifs = (adb -s $serial reverse --list 2>$null) -join "`n"
                foreach ($port in $ports) {
                    if ($actifs -notmatch "tcp:$port\b") { adb -s $serial reverse tcp:$port tcp:$port 2>$null | Out-Null }
                }
            }
        } catch {
            # Telephone debranche : on reessaiera au tour suivant, sans bruit.
        }
        Start-Sleep -Seconds 3
    }
}
Write-Host "   actif (tache $($surveillant.Id))" -ForegroundColor Green

try {
    Write-Host "7. Lancement" -ForegroundColor Cyan
    flutter run --dart-define=RAKIRE_API=http://localhost:$api @args
} finally {
    Stop-Job $surveillant -ErrorAction SilentlyContinue
    Remove-Job $surveillant -Force -ErrorAction SilentlyContinue
    Write-Host "Surveillance des tunnels arretee." -ForegroundColor DarkGray
}
