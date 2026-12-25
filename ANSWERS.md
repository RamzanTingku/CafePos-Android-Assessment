# Answers

Run `./gradlew :app:testDebugUnitTest --tests "com.devsstream.cafe.AppendixAnswersTest" --info`. This executes the same pricing engine as the app and prints `Q1:` through `Q6:`.

## Q1
Appendix B payables:

| Order | Payable |
|---|---:|
| O1 | 347.00 BDT |
| O2 | 621.00 BDT |
| O3 | 988.00 BDT |
| O4 | 1,213.00 BDT |
| O5 | 520.00 BDT |
| O6 | 970.00 BDT |
| **Day total** | **4,659.00 BDT** |

## Q2
- Cash total: 2,325.00 BDT
- Card total: 2,334.00 BDT

For O3, the 500.00 BDT card part and 488.00 BDT remainder cash are counted separately.

## Q3
Croissant, 9 units.

## Q4
O3 step-by-step:

1. Iced Tea Large: `150.00 BDT × 3 = 450.00 BDT`
2. Chicken Sandwich: `320.00 BDT × 2 = 640.00 BDT`
3. P1: no bakery line, P1 = `0`
4. P2: 10% of beverage total `450.00 × 10% = 45.00 BDT`
5. Subtotal: `450.00 + 640.00 - 45.00 = 1,045.00 BDT`
6. C1: `10% × 1,045.00 = 104.50 BDT`; T1 = `80.00 BDT`; C1 wins
7. Discounted subtotal: `1,045.00 - 104.50 = 940.50 BDT`
8. VAT: `940.50 × 5% = 47.025 BDT = 4,702.5 poisha`
9. Round VAT half-up to poisha: `4,703 poisha = 47.03 BDT`
10. Payable before final rounding: `940.50 + 47.03 = 987.53 BDT`
11. Final payable rounded half-up to whole BDT: `988 BDT`

## Q5
For a card amount of 1,077 BDT:

- `t = 0 s`: call `charge(107700, ref)` once. The legacy terminal sets status APPROVED and records attempts(ref)=1; tail 77 means it deliberately sends no callback.
- `t = 1-14 s`: the app stays waiting and does not call `charge()` again.
- `t = 15 s`: timeout fires, the app calls `queryStatus(ref)` as required.
- Status is APPROVED, so the app records exactly one approved card payment and marks the order paid.
- Terminal afterwards contains exactly **one charge**: `attempts(ref) == 1`.

## Q6
With one additional Brownie, the payable is **1,216 BDT**. P1 remains 120.00 BDT because the bakery unit count changes from 4 to 5, and both produce `floor(units / 3) = 1`; the cheapest bakery unit remains a 120.00 BDT Brownie in both orders.

The new subtotal is 1,278.00 BDT. C1 is now capped at 120.00 BDT, leaving 1,158.00 BDT; VAT is 57.90 BDT and 1,215.90 BDT rounds half-up to **1,216 BDT**.
