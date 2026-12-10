# The CUDA 13 libraries the GPU build of ONNX Runtime 1.32 asks for (cudart64_13, cublas64_13,
# cublasLt64_13, cufft64_12, cudnn64_9 of CUDA 13 and the parts of cuDNN) and NVRTC, which compiles the
# fittings' own kernels for the card at their start (nvrtc64_130_0), taken from NVIDIA's own wheels on
# PyPI rather than from the CUDA toolkit and cuDNN installers: a wheel is a zip, its DLLs are all
# that is needed, and nothing is installed system-wide. They go into the data folder of run.bat (data\cuda), where
# the application looks for them when started with recommend4me.gpu=true. CUDA 13 asks for a driver of 580 at least.
#
#   powershell -ExecutionPolicy Bypass -File tools\fetch-cuda.ps1
#   powershell -ExecutionPolicy Bypass -File tools\fetch-cuda.ps1 -Only nvidia-cuda-nvrtc
#
# -Only: of the packages those named alone — one added to the list, fetched without the rest.
#
# NVRTC is taken no newer than the CUDA the driver of this machine carries (nvidia-smi, "CUDA UMD Version"): the PTX of
# a newer one the driver refuses as it loads the kernels (error 222, cudaErrorUnsupportedPtxVersion — NVRTC 13.5 on a
# driver of CUDA 13.3). The rest are taken as they come: a library of any CUDA 13 works with any driver of CUDA 13.
#
# The libraries of another CUDA left in the folder are removed first: cuDNN keeps its name (cudnn64_9) whichever CUDA
# it was built for, and the runtime loads every library of the folder. About 1 GB of downloads.
param([string[]]$Only)
$ErrorActionPreference = 'Stop'
$target = Join-Path $PSScriptRoot '..\data\cuda'
$work = Join-Path $env:TEMP 'recommend4me-cuda-wheels'
New-Item -ItemType Directory -Force $target, $work | Out-Null
Add-Type -AssemblyName System.IO.Compression.FileSystem

# The CUDA the driver carries, what NVRTC may compile for at most
$smi = & nvidia-smi -q
$told = ($smi | Select-String 'CUDA UMD Version\s*:\s*([0-9]+\.[0-9]+)').Matches.Groups[1].Value
if (-not $told) { throw 'nvidia-smi told no CUDA UMD Version: the driver of the card is not seen' }
$driver = [version]$told
Write-Host "The driver carries CUDA $driver"

$packages = 'nvidia-cuda-runtime', 'nvidia-cublas', 'nvidia-cufft', 'nvidia-cudnn-cu13', 'nvidia-cuda-nvrtc'
if ($Only) {
    $packages = $packages | Where-Object { $Only -contains $_ }
} else {
    Get-ChildItem $target -Filter '*.dll' | Remove-Item
}
foreach ($package in $packages) {
    $release = Invoke-RestMethod "https://pypi.org/pypi/$package/json"
    if ($package -eq 'nvidia-cuda-nvrtc') {
        # Of the versions the driver's CUDA holds, the newest: a release candidate ('13.4.46rc1') is no version, left out
        $version =
            $release.releases.PSObject.Properties.Name |
            Where-Object { $_ -as [version] -and [version]::new($_).Major -eq $driver.Major -and [version]::new($_).Minor -le $driver.Minor } |
            Sort-Object { [version]$_ } |
            Select-Object -Last 1
        if (-not $version) { throw "no $package of CUDA up to $driver" }
        $wheel = $release.releases.$version | Where-Object { $_.filename -like '*win_amd64.whl' } | Select-Object -First 1
    } else {
        $version = $release.info.version
        $wheel = $release.urls | Where-Object { $_.filename -like '*win_amd64.whl' } | Select-Object -First 1
    }
    if (-not $wheel) { throw "no wheel of $package $version for Windows" }
    $file = Join-Path $work $wheel.filename
    if (-not (Test-Path $file) -or (Get-Item $file).Length -ne $wheel.size) {
        Write-Host "$package ${version}: $([math]::Round($wheel.size / 1MB)) MB"
        curl.exe -L --fail -o $file $wheel.url
        if ($LASTEXITCODE -ne 0) { throw "$package was not downloaded" }
    }
    $zip = [IO.Compression.ZipFile]::OpenRead($file)
    try {
        # Not nvblas (a BLAS that takes over the calls of others) nor cufftw: the runtime asks for neither
        $zip.Entries | Where-Object { $_.Name -like '*.dll' -and $_.Name -notlike 'nvblas*' -and $_.Name -notlike 'cufftw*' } | ForEach-Object {
            # A library of another version of the same name (nvrtc-builtins64_133 beside _135) goes: the runtime loads
            # every library of the folder, and NVRTC asks for its builtins by name
            $name = $_.Name
            $family = $name -replace '64_[0-9_]+(\.alt)?\.dll$', '64_*.dll'
            Get-ChildItem $target -Filter $family | Where-Object { $_.Name -ne $name } | Remove-Item
            [IO.Compression.ZipFileExtensions]::ExtractToFile($_, (Join-Path $target $name), $true)
        }
    } finally {
        $zip.Dispose()
    }
}
Remove-Item -Recurse -Force $work
Write-Host "CUDA libraries are in $target"
