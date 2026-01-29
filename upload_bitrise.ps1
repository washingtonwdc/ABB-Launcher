param(
    [Parameter(Mandatory=$true)] [string]$AuthToken,
    [Parameter(Mandatory=$true)] [string]$ArtifactUuid,
    [Parameter(Mandatory=$true)] [string]$FilePath
)

# Configurações Fixas
$AppSlug = "81dd7157-8466-427a-b457-0b27ca37a76b"
$BaseUrl = "https://api.bitrise.io/release-management/v1/connected-apps/$AppSlug/installable-artifacts/$ArtifactUuid"

# Verificar arquivo
if (-not (Test-Path $FilePath)) {
    Write-Error "Arquivo não encontrado: $FilePath"
    exit 1
}

$FileItem = Get-Item $FilePath
$FileName = $FileItem.Name
$FileSize = $FileItem.Length

Write-Host "--- Iniciando Upload para Bitrise ---"
Write-Host "Arquivo: $FileName ($FileSize bytes)"
Write-Host "Artifact UUID: $ArtifactUuid"
Write-Host ""

# 1. Get Upload URL
Write-Host "1. Obtendo URL de upload..."
$UploadUrlEndpoint = "$BaseUrl/upload-url?file_name=$FileName&file_size_bytes=$FileSize"
try {
    $Response1 = Invoke-RestMethod -Uri $UploadUrlEndpoint -Method Get -Headers @{ "Authorization" = $AuthToken }
    $UploadUrl = $Response1.upload_url
    
    if (-not $UploadUrl) {
        Write-Error "Falha ao obter URL de upload. Resposta: $($Response1 | ConvertTo-Json -Depth 5)"
        exit 1
    }
    Write-Host "   URL obtida com sucesso."
} catch {
    Write-Error "Erro na Requisição #1: $_"
    exit 1
}

# 2. Upload File
Write-Host "2. Enviando arquivo..."
try {
    # Determinar Content-Type
    $ContentType = if ($FileName.EndsWith(".aab")) { "application/x-authorware-bin" } else { "application/vnd.android.package-archive" }
    
    # Headers específicos exigidos pelo Bitrise/Google Storage
    $Headers = @{
        "Content-Type" = $ContentType
        "X-Goog-Content-Length-Range" = "0,$FileSize"
    }

    # Nota: Invoke-RestMethod para PUT com arquivo grande pode ser lento ou consumir muita memória.
    # Usando .NET WebClient ou HttpClient para melhor controle se necessário, mas Invoke-RestMethod é mais simples.
    Invoke-RestMethod -Uri $UploadUrl -Method Put -InFile $FilePath -Headers $Headers
    Write-Host "   Arquivo enviado com sucesso."
} catch {
    Write-Error "Erro na Requisição #2 (Upload): $_"
    exit 1
}

# 3. Check Status
Write-Host "3. Verificando status..."
try {
    $StatusEndpoint = "$BaseUrl/status"
    $Response3 = Invoke-RestMethod -Uri $StatusEndpoint -Method Get -Headers @{ "Authorization" = $AuthToken }
    
    Write-Host "--- Status Final ---"
    Write-Host "Status: $($Response3.status)"
    Write-Host "Detalhes: $($Response3 | ConvertTo-Json -Depth 2)"
} catch {
    Write-Error "Erro na Requisição #3: $_"
    exit 1
}
