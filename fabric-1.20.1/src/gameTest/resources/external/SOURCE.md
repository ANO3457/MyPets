# External house fixtures — tests only

Source: https://github.com/ksoichiro/BeginnersDelight

Pinned commit: `ab64c432143f8f9d2617aeeb62ca545901e460e6`

Original paths: `common/1.21.1/src/main/resources/data/beginnersdelight/structure/starter_house1.nbt` and `starter_house2.nbt`.

Downloaded unchanged for isolated Minecraft 1.20.1 copying tests. The structure contains vanilla blocks already supported by 1.20.1; the test must verify every palette ID rather than silently substituting air. The original house is pasted into the real GameTest world, selected and recorded by the same blueprint capture code as the player tool, then rebuilt by the actual pet and compared.

`starter_house1.nbt` SHA-256: `079d3376b627456d6e44a985fad5e8dae143caa52cc86378af94f7b70e85b1bc`.

License: project GNU LGPL v3.0; `COPYING`, `COPYING.LESSER` and `THIRD_PARTY_LICENSES.md` are preserved alongside the unchanged fixtures. These test files are excluded from the released mod JAR and installation ZIP. No external code is executed.
