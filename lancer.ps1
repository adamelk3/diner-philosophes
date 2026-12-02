$r = $PSScriptRoot
$jvm = @("-Xmx64m", "-Xss256k", "-XX:+UseSerialGC", "-XX:TieredStopAtLevel=1", "-XX:ReservedCodeCacheSize=24m", "-XX:MaxMetaspaceSize=96m")
$jvmGraphe = @("-Xmx512m", "-Xss256k", "-XX:+UseSerialGC", "-XX:TieredStopAtLevel=1", "-XX:ReservedCodeCacheSize=24m")
$moniteur = "--philo.monitor-url=http://localhost:8070"

function Lancer($jar, $argsList, $options = $jvm) {
    $chemin = Join-Path $r $jar
    if (-not (Test-Path $chemin)) { Write-Error "Jar introuvable : $jar. Compilez d'abord : .\mvnw.cmd install"; exit 1 }
    Start-Process java -WindowStyle Hidden -ArgumentList ($options + @("-jar", "`"$chemin`"") + $argsList +
        @("--server.tomcat.threads.min-spare=2", "--lancement=philo"))
}

Lancer "partie1-philosophes-gates\monitor-service\target\p1-monitor-service.jar" @("--server.port=8070")
Lancer "partie2-superviseur-naif\supervisor-service\target\p2-supervisor-service.jar" @("--server.port=8090")
Lancer "partie3-section-critique\3.1-3.2-verrou\supervisor-service\target\p3-supervisor-service.jar" @("--server.port=8091")

$pairs = (0..4 | ForEach-Object { "http://localhost:$(8401 + $_)" }) -join ","
for ($i = 0; $i -lt 5; $i++) {
    Lancer "partie1-philosophes-gates\philosopher-service\target\p1-philosopher-service.jar" @(
        "--server.port=$(8101 + $i)", "--philo.id=P$i", $moniteur, "--philo.actif=false")
    Lancer "partie2-superviseur-naif\philosopher-service\target\p2-philosopher-service.jar" @(
        "--server.port=$(8201 + $i)", "--philo.index=$i", "--philo.nb=5", "--philo.superviseur-url=http://localhost:8090", $moniteur, "--philo.actif=false")
    Lancer "partie3-section-critique\3.1-3.2-verrou\philosopher-service\target\p3-philosopher-service.jar" @(
        "--server.port=$(8301 + $i)", "--philo.index=$i", "--philo.nb=5", "--philo.superviseur-url=http://localhost:8091", $moniteur, "--philo.actif=false")
    Lancer "partie3-section-critique\3.3-jetons\philosopher-token-service\target\p33-philosopher-token-service-exec.jar" @(
        "--server.port=$(8401 + $i)", "--philo.id=$i", "--philo.pairs=$pairs", $moniteur, "--philo.actif=false")
}

$workers = (1..4 | ForEach-Object { "http://localhost:$(8600 + $_)" }) -join ","
for ($i = 1; $i -le 4; $i++) {
    Lancer "partie5-master-worker\worker-service\target\p5-worker-service.jar" @("--server.port=$(8600 + $i)", "--philo.id=P$i") $jvmGraphe
}
Lancer "partie5-master-worker\master-service\target\p5-master-service.jar" @("--server.port=8600", "--philo.id=P0", "--master.workers=$workers") $jvmGraphe

Lancer "tableau-de-bord\target\tableau-de-bord.jar" @("--server.port=8000", "--tableau.racine=`"$r`"")

Write-Host "Tableau de bord : http://localhost:8000  (les 28 services sont prets en 30 a 60 s ; voir la page Services)"
Write-Host "Arret : .\arreter.ps1"
