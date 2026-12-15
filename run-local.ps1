param(
    [switch]$Build,
    [switch]$Railway
)

$ErrorActionPreference = 'Stop'

if ($Railway) {
    $environmentFile = Join-Path $PSScriptRoot '.env.railway'
    if (-not (Test-Path -LiteralPath $environmentFile -PathType Leaf)) {
        throw 'Railway configuration file .env.railway is missing. Create it with DB_URL, DB_USER, and DB_PASSWORD.'
    }

    foreach ($line in Get-Content -LiteralPath $environmentFile) {
        if ($line -match '^\s*(?:#|$)') {
            continue
        }
        if ($line -notmatch '^\s*(DB_URL|DB_USER|DB_PASSWORD)\s*=\s*(.*?)\s*$') {
            throw 'Invalid entry in .env.railway; expected DB_URL, DB_USER, or DB_PASSWORD.'
        }
        [Environment]::SetEnvironmentVariable($Matches[1], $Matches[2], 'Process')
    }

    foreach ($name in 'DB_URL', 'DB_USER', 'DB_PASSWORD') {
        if ([string]::IsNullOrWhiteSpace([Environment]::GetEnvironmentVariable($name, 'Process'))) {
            throw "Railway configuration is missing $name."
        }
    }
}

$maven = Get-Command mvn -ErrorAction SilentlyContinue
if ($maven) {
    $mavenCommand = $maven.Source
} elseif ($env:MAVEN_HOME -and (Test-Path (Join-Path $env:MAVEN_HOME 'bin\mvn.cmd'))) {
    $mavenCommand = Join-Path $env:MAVEN_HOME 'bin\mvn.cmd'
} else {
    throw 'Maven was not found. Install Maven or set MAVEN_HOME to its installation directory.'
}

if ($Build) {
    & $mavenCommand compile
    if ($LASTEXITCODE -ne 0) {
        exit $LASTEXITCODE
    }
}

& $mavenCommand org.codehaus.mojo:exec-maven-plugin:3.5.0:java `
    '-Dexec.mainClass=com.jobtracker.server.ApplicationServer' `
    '-Dexec.classpathScope=runtime'
exit $LASTEXITCODE
