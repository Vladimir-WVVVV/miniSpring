param(
    [Parameter(Mandatory=$true)][string]$Docx,
    [Parameter(Mandatory=$true)][string]$OutputDirectory
)
$ErrorActionPreference='Stop'
$inputPath=[IO.Path]::GetFullPath($Docx)
$renderRoot=[IO.Path]::GetFullPath($OutputDirectory)
New-Item -ItemType Directory -Path $renderRoot -Force | Out-Null
$pdfPath=Join-Path $renderRoot 'report.pdf'
$wordApp=New-Object -ComObject Word.Application
$wordApp.Visible=$false
$wordApp.DisplayAlerts=0
try {
    $reportDoc=$wordApp.Documents.Open($inputPath,$false,$false)
    $reportDoc.Fields.Update() | Out-Null
    foreach($contents in $reportDoc.TablesOfContents){ $contents.Update() }
    $reportDoc.Repaginate()
    foreach($contents in $reportDoc.TablesOfContents){ $contents.UpdatePageNumbers() }
    $pages=$reportDoc.ComputeStatistics(2)
    $reportDoc.Save()
    $reportDoc.ExportAsFixedFormat($pdfPath,17)
    $reportDoc.Close(0)
} finally { $wordApp.Quit() }
& pdftoppm -r 120 -png $pdfPath (Join-Path $renderRoot 'page')
if($LASTEXITCODE -ne 0){throw 'PDF rasterization failed'}
[pscustomobject]@{Pages=$pages;PDF=$pdfPath;DPI=120;Renderer='Microsoft Word COM + Poppler';VisualInspection='Pending manual image inspection'} | ConvertTo-Json | Set-Content -LiteralPath (Join-Path $renderRoot 'render-result.json') -Encoding utf8
Write-Output "Word pages: $pages"
