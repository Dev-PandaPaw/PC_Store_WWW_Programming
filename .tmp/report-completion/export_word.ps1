param([string]$InputDoc,[string]$OutputPdf,[switch]$Update)
$ErrorActionPreference='Stop'
$word=New-Object -ComObject Word.Application
$word.Visible=$false
$word.DisplayAlerts=0
try {
    $doc=$word.Documents.Open($InputDoc,$false,(!$Update))
    if ($Update) {
        foreach ($styleId in @(-20,-21,-22)) {
            $tocStyle=$doc.Styles.Item($styleId)
            $tocStyle.Font.Name='Times New Roman'
            $tocStyle.Font.Size=11
            $tocStyle.ParagraphFormat.SpaceBefore=0
            $tocStyle.ParagraphFormat.SpaceAfter=0
            $tocStyle.ParagraphFormat.LineSpacingRule=0
        }
        $doc.Fields.Update() | Out-Null
        $doc.Repaginate()
        foreach ($toc in $doc.TablesOfContents) { $toc.Update() }
        $doc.Repaginate()
        foreach ($toc in $doc.TablesOfContents) { $toc.UpdatePageNumbers() }
        $doc.Save()
    }
    $doc.ExportAsFixedFormat($OutputPdf,17)
    Write-Output ('Pages: '+$doc.ComputeStatistics(2))
    $doc.Close(0)
} finally { $word.Quit() }
