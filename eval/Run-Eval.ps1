<#
  Relevance + latency baseline for GSearch.

  For each query in queries.csv it calls /api/search and finds where the expected page ranks.
  Reports MRR@10, hit@1/3/10 and latency percentiles. Run it BEFORE and AFTER a ranking
  change and keep both CSVs: the difference is your measured result.

  Usage:
    .\eval\Run-Eval.ps1 -BaseUrl https://gsearch-19c9.onrender.com -OutFile eval\baseline.csv
    .\eval\Run-Eval.ps1 -BaseUrl http://localhost:8080            -OutFile eval\bm25.csv

  Notes:
    * 'expected' is the exact page title. A query whose expected page is not in the
      index scores 0, so correct queries.csv if a title does not match your data.
    * The server ignores summary=false until the BM25 build is deployed, so latencies from
      an older build include the Groq call. Compare MRR across builds, not latency.
#>
param(
    [string]$BaseUrl = "http://localhost:8080",
    [string]$QueriesFile = (Join-Path $PSScriptRoot "queries.csv"),
    [string]$OutFile = ""
)

$rows = Import-Csv $QueriesFile
$base = $BaseUrl.TrimEnd('/')

function Get-Search([string]$query, [int]$timeout) {
    $uri = "$base/api/search?query=$([uri]::EscapeDataString($query))&size=10&summary=false"
    return Invoke-RestMethod -Uri $uri -TimeoutSec $timeout
}

Write-Host "Warming up $base (a sleeping free-tier instance can take about a minute)..."
try { [void](Get-Search "algorithm" 180) } catch { Write-Host "Warm-up failed: $($_.Exception.Message)" }

$results = @()
foreach ($r in $rows) {
    $rank = 0
    $ms = 0
    $err = ""
    $sw = [Diagnostics.Stopwatch]::StartNew()
    try {
        $resp = Get-Search $r.query 60
        $sw.Stop()
        $ms = [math]::Round($sw.Elapsed.TotalMilliseconds)
        for ($i = 0; $i -lt $resp.results.Count; $i++) {
            if ($resp.results[$i].title -eq $r.expected) { $rank = $i + 1; break }
        }
    } catch {
        $sw.Stop()
        $ms = [math]::Round($sw.Elapsed.TotalMilliseconds)
        $err = $_.Exception.Message
    }
    $rr = 0.0
    if ($rank -gt 0) { $rr = 1.0 / $rank }
    $results += [pscustomobject]@{ Query = $r.query; Expected = $r.expected; Rank = $rank; RR = [math]::Round($rr, 3); Ms = $ms; Error = $err }
}

$results | Format-Table Query, Rank, RR, Ms -AutoSize

$n = $results.Count
$mrr = ($results | Measure-Object RR -Sum).Sum / $n
$h1 = @($results | Where-Object { $_.Rank -eq 1 }).Count
$h3 = @($results | Where-Object { $_.Rank -ge 1 -and $_.Rank -le 3 }).Count
$h10 = @($results | Where-Object { $_.Rank -ge 1 }).Count
$sorted = @($results | Sort-Object Ms | ForEach-Object { $_.Ms })
$p50 = $sorted[[math]::Max(0, [math]::Ceiling(0.50 * $n) - 1)]
$p95 = $sorted[[math]::Max(0, [math]::Ceiling(0.95 * $n) - 1)]

Write-Host ""
Write-Host ("Queries: {0}   MRR@10: {1:N3}   hit@1: {2}/{0}   hit@3: {3}/{0}   hit@10: {4}/{0}" -f $n, $mrr, $h1, $h3, $h10)
Write-Host ("Latency p50: {0} ms   p95: {1} ms" -f $p50, $p95)
if (@($results | Where-Object { $_.Error }).Count -gt 0) { Write-Host "Some requests failed; see the Error column in the CSV." }

if ($OutFile) {
    $results | Export-Csv -NoTypeInformation -Path $OutFile
    Write-Host "Saved $OutFile"
}
