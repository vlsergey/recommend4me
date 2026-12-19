# Measuring two-column products

[Issue #178](https://github.com/vlsergey/recommend4me/issues/178) asks whether a
shared product can beat cuBLAS on the shapes used by the bilinear suggester.
This is a test-only implementation of the two-column example in
[section 2 of Uznański's paper](https://github.com/izulin/thinmatmul/blob/main/main.tex).
It makes no change to the application. [Pathway](https://pathway.com/blog/pathway-makes-matrix-multiplication-over-20-percent-faster)
has described additional techniques called AltSign and ARMOR. The published
example alone cannot reproduce the company's measurements.

## Run the checks

From the repository root, with the project's JDK and Gradle wrapper, run

```powershell
.\gradlew.bat :libs:matrix:test --tests '*TwoColumnsTest' --console=plain
```

For the GPU test, use a Windows checkout with the CUDA libraries from
[fetch-cuda.ps1](../fetch-cuda.ps1) in `data/cuda`. Make sure the card is idle.
The test needs NVRTC and cuBLAS. With no CUDA libraries it is skipped.
Gradle may cache a previous result. To collect fresh times run

```powershell
.\gradlew.bat :libs:matrix:test --tests '*TwoColumnsOnCardTest' -PallTests --rerun --info
```

The test checks correctness and reports the median time on the device.
It never fails a build on a timing threshold. The inputs and output buffers
are already allocated on the card. The timed interval includes all kernels
needed for a product. CPU transfers, compilation and correctness checks are outside it.
The measurements in the issue include the device and software versions.

## What is being measured

`ItemProducts.coordinates` needs the product of row-major weights and the
transpose of a block of features. The input shapes are `[m,k]` and `[n,k]`,
the result is `[m,n]`. Both inputs use BF16. The sum and output use FP32.

When a tile needs both `Ma` and `Mᵀb`, one multiplication per entry suffices.
Form `P[i,j] = M[i,j] × (a[j] + b[i])`. Subtract `b[i]` times the row sum
of M from the row sum of P. This yields the first result. The same operation
along columns using `a[j]` gives the second. Apply this identity three times
to a row of blocks `[A B]`, using A, Bᵀ and A+Bᵀ. This allows both output
columns to reuse products, at the cost of more additions and reductions.

For one complete 32 × 64 strip and two output columns, the construction
uses 3 × 32² + 6 × 32 = 3,264 multiplications including corrections. Direct
multiplication uses 4,096. This count excludes scaling and padding. It cannot
predict time on tensor cores. The CUDA test stores one partial result per
strip and output element, then sums the strips. With m = 480, k = 1,024 and
n = 10,000 the partials alone take 307,200,000 bytes. This temporary traffic
is part of the cost of the experiment.

## Reproduce the rounding stress test

With Python 3 and NumPy installed, run `python tools/thin-matmul/rounding.py`.
The script checks exact small integer inputs, then measures the relative
L2 error of each result column against a double-precision product of the
same BF16 inputs. The unequal case scales down the first column by 1,024.

The script deliberately tries rounding the mixed operands back to BF16
to isolate the effect of that extra conversion. Normalizing columns by
powers of two before mixing them can protect the smaller column. The CUDA
experiment keeps the mixed operands in FP32. These are tests of numerical
error in matrix entries. They do not measure model accuracy.
