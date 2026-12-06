<#
Manual check of the spot lookup (GET /spot/lookup) on ~45 known lakes, reservoirs, bays and the sea.
Run it yourself, only while the backend is running:

  .\scripts\test-water-lookup.ps1                  # asks for the login and password
  .\scripts\test-water-lookup.ps1 -DelaySeconds 60  # even slower (default 30 s, ~25 minutes in all)

The test is slow on purpose: it waits between points and takes about 25 minutes.
Every lookup makes the backend ask Nominatim (OpenStreetMap) a few times. Its policy allows about
one request a second, and it BLOCKS addresses that send more (HTTP 629). So do not run this more
than once in a while; the script stops by itself if Nominatim already blocks you.
#>
param(
    [string]$Base = 'http://localhost:8080/api/v1',
    [string]$Username,
    [string]$Password,
    [int]$DelaySeconds = 30,
    # only the cases whose name matches one of these patterns, e.g. -Only 'Mamry','Vistula*'
    [string[]]$Only
)

$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8

# kind: inland = lake/reservoir/quarry, sea, river, land = not on water.  token = part of the expected name
# (no accents, lower case); empty = any name is fine. Points are inside the water body.
$cases = @(
    @{ Name = 'Sniardwy';             Lat = 53.75967; Lng = 21.73309; Kind = 'inland'; Token = 'sniardwy' },
    @{ Name = 'Mamry';                Lat = 54.18;    Lng = 21.70;    Kind = 'inland'; Token = 'mamry' },
    @{ Name = 'Jeziorak';             Lat = 53.4022;  Lng = 15.7610;  Kind = 'inland'; Token = 'jeziorak' },
    @{ Name = 'Hancza';               Lat = 54.2635;  Lng = 22.8126;  Kind = 'inland'; Token = 'hancza' },
    @{ Name = 'Charzykowskie';        Lat = 53.7744;  Lng = 17.5061;  Kind = 'inland'; Token = 'charzykowskie' },
    @{ Name = 'Lebsko';               Lat = 54.7530;  Lng = 17.5157;  Kind = 'inland'; Token = 'lebsko' },
    @{ Name = 'Drawsko';              Lat = 53.6509;  Lng = 16.1677;  Kind = 'inland'; Token = 'drawsko' },
    @{ Name = 'Wdzydze';              Lat = 54.0260;  Lng = 17.9322;  Kind = 'inland'; Token = '' },
    @{ Name = 'Radunskie';            Lat = 53.9244;  Lng = 18.3849;  Kind = 'inland'; Token = 'radunskie' },
    @{ Name = 'Rudnickie Wielkie';    Lat = 53.4336;  Lng = 18.7451;  Kind = 'inland'; Token = 'rudnick' },
    @{ Name = 'Pile';                 Lat = 53.6138;  Lng = 16.4492;  Kind = 'inland'; Token = 'pile' },
    @{ Name = 'Kierskie';             Lat = 52.4573;  Lng = 16.7910;  Kind = 'inland'; Token = 'kierskie' },
    @{ Name = 'Maltanskie';           Lat = 52.4038;  Lng = 16.9620;  Kind = 'inland'; Token = 'maltanskie' },
    @{ Name = 'Powidzkie';            Lat = 52.4036;  Lng = 17.9381;  Kind = 'inland'; Token = 'powidzkie' },
    @{ Name = 'Lednica';              Lat = 52.5382;  Lng = 17.3759;  Kind = 'inland'; Token = 'lednica' },
    @{ Name = 'Bytynskie';            Lat = 52.5044;  Lng = 16.4953;  Kind = 'inland'; Token = 'bytynskie' },
    @{ Name = 'Druzno';               Lat = 54.0857;  Lng = 19.4837;  Kind = 'inland'; Token = 'druzno' },
    @{ Name = 'Mildzie';              Lat = 53.99637; Lng = 20.06157; Kind = 'inland'; Token = 'mildzie' },
    @{ Name = 'Ukiel (Przejma bay)';  Lat = 53.78372; Lng = 20.42151; Kind = 'inland'; Token = 'ukiel' },
    @{ Name = 'Biale (Wlodawa)';       Lat = 51.4964;  Lng = 23.5331;  Kind = 'inland'; Token = 'biale' },
    @{ Name = 'Turawskie';            Lat = 50.7254;  Lng = 18.1154;  Kind = 'inland'; Token = 'turawskie' },
    @{ Name = 'Nyskie';               Lat = 50.4539;  Lng = 17.2739;  Kind = 'inland'; Token = 'nyskie' },
    @{ Name = 'Otmuchowskie';         Lat = 50.4631;  Lng = 17.1190;  Kind = 'inland'; Token = 'otmuchowskie' },
    @{ Name = 'Czorsztynskie';        Lat = 49.4435;  Lng = 20.2626;  Kind = 'inland'; Token = 'czorsztynskie' },
    @{ Name = 'Roznowskie';           Lat = 49.7336;  Lng = 20.7161;  Kind = 'inland'; Token = 'roznowskie' },
    @{ Name = 'Zywieckie';            Lat = 49.7216;  Lng = 19.1970;  Kind = 'inland'; Token = 'zywieckie' },
    @{ Name = 'Sulejowski';           Lat = 51.4232;  Lng = 19.9172;  Kind = 'inland'; Token = 'sulejowski' },
    @{ Name = 'Zegrzynski';           Lat = 52.4912;  Lng = 21.0721;  Kind = 'inland'; Token = 'zegrzynski' },
    @{ Name = 'Dobromierz';           Lat = 50.8997;  Lng = 16.2464;  Kind = 'inland'; Token = 'dobromierz' },
    @{ Name = 'Bukowka';              Lat = 50.7148;  Lng = 15.9454;  Kind = 'inland'; Token = 'bukowka' },
    @{ Name = 'Rzeszowski';           Lat = 50.0063;  Lng = 21.9866;  Kind = 'inland'; Token = 'rzeszowski' },
    @{ Name = 'Zeslawice';            Lat = 50.1042;  Lng = 20.0330;  Kind = 'any';    Token = '' },
    @{ Name = 'Grodek quarry';        Lat = 50.2286;  Lng = 19.3112;  Kind = 'inland'; Token = 'grodek' },
    @{ Name = 'Radawka (river)';      Lat = 50.81313; Lng = 18.30137; Kind = 'river';  Token = 'radawka' },
    @{ Name = 'Vistula Lagoon';       Lat = 54.37;    Lng = 19.56;    Kind = 'sea';    Token = 'wislany' },
    @{ Name = 'Vistula Lagoon 2';     Lat = 54.38;    Lng = 19.60;    Kind = 'sea';    Token = 'wislany' },
    @{ Name = 'Szczecin Lagoon';      Lat = 53.8246;  Lng = 14.0736;  Kind = 'any';    Token = '' },
    @{ Name = 'Puck Bay';             Lat = 54.555;   Lng = 18.64;    Kind = 'sea';    Token = 'zatoka' },
    @{ Name = 'Gdynia harbour';       Lat = 54.52;    Lng = 18.56;    Kind = 'sea';    Token = '' },
    @{ Name = 'Gulf of Gdansk';       Lat = 54.6525;  Lng = 19.3338;  Kind = 'sea';    Token = 'gdanska' },
    @{ Name = 'Pomeranian Bay';       Lat = 54.2937;  Lng = 14.6510;  Kind = 'sea';    Token = 'pomorska' },
    @{ Name = 'Baltic off Hel';       Lat = 54.75;    Lng = 18.90;    Kind = 'sea';    Token = '' },
    @{ Name = 'Field (not water)';    Lat = 54.30;    Lng = 22.70;    Kind = 'land';   Token = '' }
)

function Simplify([string]$text) {
    if (-not $text) { return '' }
    $d = $text.ToLowerInvariant().Replace([string][char]0x142, 'l').Normalize([Text.NormalizationForm]::FormD)
    -join ($d.ToCharArray() | Where-Object { [Globalization.CharUnicodeInfo]::GetUnicodeCategory($_) -ne 'NonSpacingMark' })
}

# stop early when Nominatim already blocks this address: every result would be wrong
try {
    $probe = Invoke-WebRequest -UseBasicParsing -Uri 'https://nominatim.openstreetmap.org/reverse?format=jsonv2&lat=52.2&lon=21.0&zoom=10' `
        -Headers @{ 'User-Agent' = 'OnlyDive-dev-test/1.0' }
} catch {
    Write-Host 'Nominatim is not answering (blocked or down). Wait some hours and try again.' -ForegroundColor Red
    exit 2
}

if (-not $Username) { $Username = Read-Host 'Login' }
if (-not $Password) {
    $secure = Read-Host 'Password' -AsSecureString
    $Password = [Runtime.InteropServices.Marshal]::PtrToStringAuto([Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure))
}
$login = Invoke-RestMethod -Method Post -Uri "$Base/auth/logIn" -ContentType 'application/json' `
    -Body (@{ username = $Username; password = $Password } | ConvertTo-Json)
$headers = @{ Authorization = "Bearer $($login.jwtToken)" }

if ($Only) { $Only = @($Only | ForEach-Object { $_ -split ',' }) }  # -File passes 'a','b' as one string
if ($Only) { $cases = @($cases | Where-Object { $name = $_.Name; @($Only | Where-Object { $name -like $_ }).Count -gt 0 }) }
$failed = 0
$i = 0
foreach ($c in $cases) {
    $i++
    try {
        $url = '{0}/spot/lookup?lat={1}&lng={2}' -f $Base, $c.Lat.ToString([cultureinfo]::InvariantCulture), $c.Lng.ToString([cultureinfo]::InvariantCulture)
        # decode as UTF-8 ourselves: Windows PowerShell 5.1 would read the Polish letters as Latin-1
        $raw = Invoke-WebRequest -UseBasicParsing -Uri $url -Headers $headers
        $r = [Text.Encoding]::UTF8.GetString($raw.RawContentStream.ToArray()) | ConvertFrom-Json
        $type = [string]$r.siteType
        $typeOk = switch ($c.Kind) {
            'inland' { $r.onWater -and @('LAKE', 'RESERVOIR', 'QUARRY') -contains $type }
            'sea'    { $r.onWater -and $type -eq 'SEA' }
            'river'  { $r.onWater -and $type -eq 'RIVER' }
            'land'   { -not $r.onWater }
            default  { [bool]$r.onWater }
        }
        $nameOk = (-not $c.Token) -or (Simplify $r.suggestedName).Contains($c.Token)
        $ok = $typeOk -and $nameOk
        if (-not $ok) { $failed++ }
        $label = if ($ok) { 'PASS' } else { 'FAIL' }
        $color = if ($ok) { 'Green' } else { 'Red' }
        $shown = if ($r.suggestedName) { $r.suggestedName } else { '(no name)' }
        Write-Host ('{0} [{1,2}/{2}] {3,-22} -> {4,-9} {5}  [{6}]' -f $label, $i, $cases.Count, $c.Name, $(if ($r.onWater) { $type } else { 'not water' }), $shown, ($r.sources -join ', ')) -ForegroundColor $color
    } catch {
        $failed++
        Write-Host ('ERR  [{0,2}/{1}] {2,-22} {3}' -f $i, $cases.Count, $c.Name, $_.Exception.Message) -ForegroundColor Red
    }
    Start-Sleep -Seconds $DelaySeconds
}

Write-Host ''
Write-Host ('{0} of {1} passed' -f ($cases.Count - $failed), $cases.Count) -ForegroundColor $(if ($failed) { 'Red' } else { 'Green' })
exit $(if ($failed) { 1 } else { 0 })
