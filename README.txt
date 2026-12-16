CS240 Final Project -- MiiBrawler.asm

Custom-made MIPS Assembly language for MARS LE
Based off of the move set for the Mii Brawler from Super Smash Bros. Ultimate

Latest Build: MiiBrawler1

All programs seen throughout all 3 modules are included in the repo.

To run the project, take both MiiBrawler1.java and MiiBrawler1.jar files and place them into the "customlangs" folder. Assuming you are at the main MARS folder, customlangs can be found through the following path: mars/mips/instructions/customlangs.

To inspect the project, open MiiBrawler1.java in a valid Java IDE. The one used for this project was IntelliJ. The .java file has automated tests. These tests can be ran with the command, "java -cp out;Mars.jar mars.mips.instructions.customlangs.MiiBrawler1"

This is the output of all of the tests:
PASS  T1  add: 30+24=54 and -5+3=-2
PASS  T2  add overflow MAX_VALUE+1 -> ArithmeticException
PASS  T2b add overflow MIN_VALUE+(-1) -> ArithmeticException
PASS  T3  sub: 80-16=64
PASS  T3b sub overflow MIN_VALUE-1 -> ArithmeticException
PASS  T4  counter/feint/sidestep of 80,16 = 16/80/64
PASS  T5  smash 5<<2=20, recoil 80>>>4=5, recoil -1>>>28=15
PASS  T6  smash shamt -1 -> IllegalArgumentException
PASS  T6b recoil shamt 32 -> IllegalArgumentException
PASS  T7  reach 3<4=1, 4<3=0, 5<5=0, -1<1=1 (signed)
PASS  T8  shotput 0x1001 = 0x10010000
PASS  T8b shotput 0x10000 (17 bits) -> IllegalArgumentException
PASS  T8c shotput -1 -> IllegalArgumentException
PASS  T9  effective address +12, -4 and 0x8000 sign extension
PASS  T10 aligned address gives no error
PASS  T10b misaligned load message
PASS  T10c misaligned store message
PASS  T11 taunt reads "KO!" and stops at NUL
PASS  T11b taunt string with no NUL byte -> IllegalStateException
PASS  T12 percent text 48 -> "48%\n", -5 -> "-5%\n"
PASS  T13 all 21 encodings are 32 valid bits
PASS  T14 validator rejects short encoding
PASS  T14b validator rejects illegal character
PASS  T14c validator rejects 33-bit encoding
PASS  T15 no two encodings conflict
PASS  T15b conflict detector flags identical encodings
PASS  T16 populate() builds 21 instructions
PASS  T16b mnemonics are unique and match the encoding table
PASS  T16c at least 12 instructions
PASS  T16d language has a name and description

Passed: 30   Failed: 0
exit code: 0


Created by Jonah Advento and Markelle Angelo Castro
Code created with assistance from Claude AI
