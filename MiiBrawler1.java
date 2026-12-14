package mars.mips.instructions.customlangs;
import mars.simulator.*;
import mars.mips.hardware.*;
import mars.*;
import mars.util.*;
import mars.mips.instructions.*;
import java.util.*;

/**
 * BrawlerASM - a custom MARS language inspired by the Super Smash Bros. Ultimate Mii Brawler.
 * Version 1.1 (adds helper methods and the automated self-tests).
 * The class is named MiiBrawler1 so that it matches this file name (Java requires this).
 *
 * Theme: registers hold damage percentages and hit counters; instructions are Brawler moves.
 *   Jab / Combo / Guard ........ arithmetic          Counter / Feint / Sidestep ... logic
 *   Smash / Recoil ............. shifts               Reach ....................... compare
 *   Clash / Onslaught / Dash ... branches and jumps   Rally / Recover ............. call / return
 *   Shot Put / Grab / Throw .... upper-imm, load, store
 *   Taunt / Percent / Scout / KO  console I/O and program exit
 *
 * Every arithmetic/logic/memory/control instruction keeps the opcode/funct of the MIPS
 * instruction it is derived from. I/O instructions use unused encodings.
 *
 * Build (from the MARS folder, Windows):
 *   javac -d out mars/mips/instructions/customlangs/MiiBrawler1.java
 *   jar cf MiiBrawler1.jar -C out .
 *   rmdir /S /Q out
 * Drop MiiBrawler1.jar into the customlangs folder and pick it in the Language Switcher tool.
 *
 * Run the automated self-tests (after javac, BEFORE the rmdir step; add Mars.jar to the
 * classpath if the MARS classes are not already in the current folder):
 *   java -cp out;Mars.jar mars.mips.instructions.customlangs.MiiBrawler1
 * Exit code 0 = all tests passed, 1 = at least one failed.
 */
public class MiiBrawler1 extends CustomAssembly {

   @Override
   public String getName() {
      return "Mii Brawler Assembly";
   }

   @Override
   public String getDescription() {
      return "Chain jabs, kicks and throws like the Smash Ultimate Mii Brawler";
   }

   // ---- binary encodings (single source of truth; also checked by the self-tests) ----------

   static final Map<String, String> ENCODINGS = new LinkedHashMap<String, String>();
   static {
      ENCODINGS.put("jab",       "001000 sssss fffff tttttttttttttttt");
      ENCODINGS.put("combo",     "000000 sssss ttttt fffff 00000 100000");
      ENCODINGS.put("guard",     "000000 sssss ttttt fffff 00000 100010");
      ENCODINGS.put("counter",   "000000 sssss ttttt fffff 00000 100100");
      ENCODINGS.put("feint",     "000000 sssss ttttt fffff 00000 100101");
      ENCODINGS.put("sidestep",  "000000 sssss ttttt fffff 00000 100110");
      ENCODINGS.put("smash",     "000000 00000 sssss fffff ttttt 000000");
      ENCODINGS.put("recoil",    "000000 00000 sssss fffff ttttt 000010");
      ENCODINGS.put("reach",     "000000 sssss ttttt fffff 00000 101010");
      ENCODINGS.put("shotput",   "001111 00000 fffff ssssssssssssssss");
      ENCODINGS.put("grab",      "100011 ttttt fffff ssssssssssssssss");
      ENCODINGS.put("throw",     "101011 ttttt fffff ssssssssssssssss");
      ENCODINGS.put("clash",     "000100 fffff sssss tttttttttttttttt");
      ENCODINGS.put("onslaught", "000101 fffff sssss tttttttttttttttt");
      ENCODINGS.put("dash",      "000010 ffffffffffffffffffffffffff");
      ENCODINGS.put("rally",     "000011 ffffffffffffffffffffffffff");
      ENCODINGS.put("recover",   "000000 fffff 00000 00000 00000 001000");
      ENCODINGS.put("taunt",     "110000 00000 00000 ffffffffffffffff");
      ENCODINGS.put("percent",   "000000 fffff 00000 00000 00000 110010");
      ENCODINGS.put("scout",     "000000 fffff 00000 00000 00000 110011");
      ENCODINGS.put("ko",        "000000 00000 00000 00000 00000 110100");
   }

   // ---- pure helpers (used by simulate() and by the self-tests) ------------------------------

   private static boolean addOverflows(int a, int b, int r) {
      return (a >= 0 && b >= 0 && r < 0) || (a < 0 && b < 0 && r >= 0);
   }

   private static boolean subOverflows(int a, int b, int r) {
      return (a >= 0 && b < 0 && r < 0) || (a < 0 && b >= 0 && r >= 0);
   }

   /** jab / combo. Throws ArithmeticException("arithmetic overflow"). */
   static int add(int a, int b) {
      int r = a + b;
      if (addOverflows(a, b, r)) throw new ArithmeticException("arithmetic overflow");
      return r;
   }

   /** guard. Throws ArithmeticException("arithmetic overflow"). */
   static int sub(int a, int b) {
      int r = a - b;
      if (subOverflows(a, b, r)) throw new ArithmeticException("arithmetic overflow");
      return r;
   }

   static int counter(int a, int b)  { return a & b; }
   static int feint(int a, int b)    { return a | b; }
   static int sidestep(int a, int b) { return a ^ b; }

   private static void checkShamt(int shamt) {
      if (shamt < 0 || shamt > 31)
         throw new IllegalArgumentException("shift amount out of range (0-31): " + shamt);
   }

   static int smash(int v, int shamt)  { checkShamt(shamt); return v << shamt; }
   static int recoil(int v, int shamt) { checkShamt(shamt); return v >>> shamt; }

   /** reach: signed less-than, 1 or 0. */
   static int reach(int a, int b) { return (a < b) ? 1 : 0; }

   /** shotput: unsigned 16-bit immediate moved to the upper half-word. */
   static int shotput(int imm) {
      if (imm < 0 || imm > 0xFFFF)
         throw new IllegalArgumentException("immediate out of range for 16 bits: " + imm);
      return imm << 16;
   }

   /** grab / throw: base register value plus sign-extended 16-bit offset. */
   static int effectiveAddress(int base, int offset) {
      return base + (offset << 16 >> 16);
   }

   /** Returns null when the address is word aligned, otherwise the required error message. */
   static String alignmentError(int address, boolean store) {
      if ((address & 3) == 0) return null;
      return (store ? "store" : "load") + " address not aligned to word boundary "
            + String.format("0x%08x", address);
   }

   /** percent: how a register is printed. */
   static String percentText(int value) {
      return value + "%\n";
   }

   /** Source of bytes for taunt; real memory in the simulator, a byte[] in the tests. */
   interface ByteSource {
      int get(int address) throws AddressErrorException;
   }

   /** taunt: collects characters from the start address up to (not including) the NUL byte. */
   static String collectCString(ByteSource src, int start) throws AddressErrorException {
      StringBuilder sb = new StringBuilder();
      int address = start;
      char ch = (char) src.get(address);
      while (ch != 0) {
         sb.append(ch);
         address++;
         ch = (char) src.get(address);
      }
      return sb.toString();
   }

   /** Returns null if the encoding is well formed, otherwise a description of the problem. */
   static String validateEncoding(String encoding) {
      String bits = encoding.replace(" ", "");
      if (bits.length() != 32) return "encoding has " + bits.length() + " bits, expected 32";
      for (int i = 0; i < bits.length(); i++) {
         char c = bits.charAt(i);
         if (c != '0' && c != '1' && c != 'f' && c != 's' && c != 't')
            return "illegal character '" + c + "' at bit " + i;
      }
      return null;
   }

   /** True when some instruction word would match both encodings (i.e. they are ambiguous). */
   static boolean encodingsConflict(String a, String b) {
      String x = a.replace(" ", ""), y = b.replace(" ", "");
      for (int i = 0; i < 32; i++) {
         char p = x.charAt(i), q = y.charAt(i);
         if ((p == '0' || p == '1') && (q == '0' || q == '1') && p != q) return false;
      }
      return true;
   }

   /** Resolves the label in token 1 and reads the string stored there. */
   private static String readLabelString(ProgramStatement statement) throws ProcessingException {
      String label = statement.getOriginalTokenList().get(1).getValue();
      int byteAddress = Globals.program.getLocalSymbolTable().getAddressLocalOrGlobal(label);
      if (byteAddress == -1) { // symbol not found
         throw new ProcessingException(statement, "taunt: label '" + label + "' is not defined",
               Exceptions.ADDRESS_EXCEPTION_LOAD);
      }
      try {
         return collectCString(new ByteSource() {
            public int get(int address) throws AddressErrorException {
               return Globals.memory.getByte(address);
            }
         }, byteAddress);
      } catch (AddressErrorException e) {
         throw new ProcessingException(statement, e);
      }
   }

   private static ProcessingException overflow(ProgramStatement statement) {
      return new ProcessingException(statement, "arithmetic overflow",
            Exceptions.ARITHMETIC_OVERFLOW_EXCEPTION);
   }

   // ---- instruction set -----------------------------------------------------------------

   @Override
   protected void populate() {

      // ================= ARITHMETIC =================

      // jab  (addi)  Fast, small damage: rt = rs + signed imm, traps on overflow
      instructionList.add(
         new BasicInstruction("jab $t0,$t1,-100",
            "Jab : set $t0 to ($t1 plus signed 16-bit immediate), trap on overflow",
            BasicInstructionFormat.I_FORMAT,
            ENCODINGS.get("jab"),
            new SimulationCode() {
               public void simulate(ProgramStatement statement) throws ProcessingException {
                  int[] operands = statement.getOperands();
                  try {
                     RegisterFile.updateRegister(operands[0],
                           add(RegisterFile.getValue(operands[1]), operands[2] << 16 >> 16));
                  } catch (ArithmeticException e) {
                     throw overflow(statement);
                  }
               }
            }));

      // combo (add)  Chain two damage values: rd = rs + rt, traps on overflow
      instructionList.add(
         new BasicInstruction("combo $t0,$t1,$t2",
            "Combo : set $t0 to ($t1 plus $t2), trap on overflow",
            BasicInstructionFormat.R_FORMAT,
            ENCODINGS.get("combo"),
            new SimulationCode() {
               public void simulate(ProgramStatement statement) throws ProcessingException {
                  int[] operands = statement.getOperands();
                  try {
                     RegisterFile.updateRegister(operands[0],
                           add(RegisterFile.getValue(operands[1]), RegisterFile.getValue(operands[2])));
                  } catch (ArithmeticException e) {
                     throw overflow(statement);
                  }
               }
            }));

      // guard (sub)  Shield absorbs damage: rd = rs - rt, traps on overflow
      instructionList.add(
         new BasicInstruction("guard $t0,$t1,$t2",
            "Guard : set $t0 to ($t1 minus $t2), trap on overflow",
            BasicInstructionFormat.R_FORMAT,
            ENCODINGS.get("guard"),
            new SimulationCode() {
               public void simulate(ProgramStatement statement) throws ProcessingException {
                  int[] operands = statement.getOperands();
                  try {
                     RegisterFile.updateRegister(operands[0],
                           sub(RegisterFile.getValue(operands[1]), RegisterFile.getValue(operands[2])));
                  } catch (ArithmeticException e) {
                     throw overflow(statement);
                  }
               }
            }));

      // ================= LOGIC =================

      // counter (and)
      instructionList.add(
         new BasicInstruction("counter $t0,$t1,$t2",
            "Counter : set $t0 to ($t1 bitwise-AND $t2)",
            BasicInstructionFormat.R_FORMAT,
            ENCODINGS.get("counter"),
            new SimulationCode() {
               public void simulate(ProgramStatement statement) throws ProcessingException {
                  int[] operands = statement.getOperands();
                  RegisterFile.updateRegister(operands[0],
                        counter(RegisterFile.getValue(operands[1]), RegisterFile.getValue(operands[2])));
               }
            }));

      // feint (or)
      instructionList.add(
         new BasicInstruction("feint $t0,$t1,$t2",
            "Feint : set $t0 to ($t1 bitwise-OR $t2)",
            BasicInstructionFormat.R_FORMAT,
            ENCODINGS.get("feint"),
            new SimulationCode() {
               public void simulate(ProgramStatement statement) throws ProcessingException {
                  int[] operands = statement.getOperands();
                  RegisterFile.updateRegister(operands[0],
                        feint(RegisterFile.getValue(operands[1]), RegisterFile.getValue(operands[2])));
               }
            }));

      // sidestep (xor)
      instructionList.add(
         new BasicInstruction("sidestep $t0,$t1,$t2",
            "Sidestep : set $t0 to ($t1 bitwise-XOR $t2)",
            BasicInstructionFormat.R_FORMAT,
            ENCODINGS.get("sidestep"),
            new SimulationCode() {
               public void simulate(ProgramStatement statement) throws ProcessingException {
                  int[] operands = statement.getOperands();
                  RegisterFile.updateRegister(operands[0],
                        sidestep(RegisterFile.getValue(operands[1]), RegisterFile.getValue(operands[2])));
               }
            }));

      // smash (sll)
      instructionList.add(
         new BasicInstruction("smash $t0,$t1,10",
            "Smash : set $t0 to ($t1 shifted left by 5-bit shift amount)",
            BasicInstructionFormat.R_FORMAT,
            ENCODINGS.get("smash"),
            new SimulationCode() {
               public void simulate(ProgramStatement statement) throws ProcessingException {
                  int[] operands = statement.getOperands();
                  RegisterFile.updateRegister(operands[0],
                        smash(RegisterFile.getValue(operands[1]), operands[2] & 0x1F));
               }
            }));

      // recoil (srl)
      instructionList.add(
         new BasicInstruction("recoil $t0,$t1,10",
            "Recoil : set $t0 to ($t1 shifted right logical by 5-bit shift amount)",
            BasicInstructionFormat.R_FORMAT,
            ENCODINGS.get("recoil"),
            new SimulationCode() {
               public void simulate(ProgramStatement statement) throws ProcessingException {
                  int[] operands = statement.getOperands();
                  RegisterFile.updateRegister(operands[0],
                        recoil(RegisterFile.getValue(operands[1]), operands[2] & 0x1F));
               }
            }));

      // reach (slt)
      instructionList.add(
         new BasicInstruction("reach $t0,$t1,$t2",
            "Reach : set $t0 to 1 if $t1 is less than $t2 (signed), else 0",
            BasicInstructionFormat.R_FORMAT,
            ENCODINGS.get("reach"),
            new SimulationCode() {
               public void simulate(ProgramStatement statement) throws ProcessingException {
                  int[] operands = statement.getOperands();
                  RegisterFile.updateRegister(operands[0],
                        reach(RegisterFile.getValue(operands[1]), RegisterFile.getValue(operands[2])));
               }
            }));

      // ================= MEMORY =================

      // shotput (lui)  Neutral-B: launch an immediate into the upper half of a register
      instructionList.add(
         new BasicInstruction("shotput $t0,100",
            "Shot Put : set high-order 16 bits of $t0 to immediate, low-order 16 bits to 0",
            BasicInstructionFormat.I_FORMAT,
            ENCODINGS.get("shotput"),
            new SimulationCode() {
               public void simulate(ProgramStatement statement) throws ProcessingException {
                  int[] operands = statement.getOperands();
                  RegisterFile.updateRegister(operands[0], shotput(operands[1] & 0xFFFF));
               }
            }));

      // grab (lw)
      instructionList.add(
         new BasicInstruction("grab $t0,-100($t1)",
            "Grab : set $t0 to contents of memory word at ($t1 plus signed 16-bit offset)",
            BasicInstructionFormat.I_FORMAT,
            ENCODINGS.get("grab"),
            new SimulationCode() {
               public void simulate(ProgramStatement statement) throws ProcessingException {
                  int[] operands = statement.getOperands();
                  int address = effectiveAddress(RegisterFile.getValue(operands[2]), operands[1]);
                  String problem = alignmentError(address, false);
                  if (problem != null)
                     throw new ProcessingException(statement, problem, Exceptions.ADDRESS_EXCEPTION_LOAD);
                  try {
                     RegisterFile.updateRegister(operands[0], Globals.memory.getWord(address));
                  } catch (AddressErrorException e) {
                     throw new ProcessingException(statement, e);
                  }
               }
            }));

      // throw (sw)
      instructionList.add(
         new BasicInstruction("throw $t0,-100($t1)",
            "Throw : store $t0 into memory word at ($t1 plus signed 16-bit offset)",
            BasicInstructionFormat.I_FORMAT,
            ENCODINGS.get("throw"),
            new SimulationCode() {
               public void simulate(ProgramStatement statement) throws ProcessingException {
                  int[] operands = statement.getOperands();
                  int address = effectiveAddress(RegisterFile.getValue(operands[2]), operands[1]);
                  String problem = alignmentError(address, true);
                  if (problem != null)
                     throw new ProcessingException(statement, problem, Exceptions.ADDRESS_EXCEPTION_STORE);
                  try {
                     Globals.memory.setWord(address, RegisterFile.getValue(operands[0]));
                  } catch (AddressErrorException e) {
                     throw new ProcessingException(statement, e);
                  }
               }
            }));

      // ================= CONTROL FLOW =================

      // clash (beq)
      instructionList.add(
         new BasicInstruction("clash $t0,$t1,label",
            "Clash : branch to label if $t0 equals $t1",
            BasicInstructionFormat.I_BRANCH_FORMAT,
            ENCODINGS.get("clash"),
            new SimulationCode() {
               public void simulate(ProgramStatement statement) throws ProcessingException {
                  int[] operands = statement.getOperands();
                  if (RegisterFile.getValue(operands[0]) == RegisterFile.getValue(operands[1])) {
                     Globals.instructionSet.processBranch(operands[2]);
                  }
               }
            }));

      // onslaught (bne)  Side-B: keep hitting until the registers match
      instructionList.add(
         new BasicInstruction("onslaught $t0,$t1,label",
            "Onslaught : branch to label if $t0 does not equal $t1",
            BasicInstructionFormat.I_BRANCH_FORMAT,
            ENCODINGS.get("onslaught"),
            new SimulationCode() {
               public void simulate(ProgramStatement statement) throws ProcessingException {
                  int[] operands = statement.getOperands();
                  if (RegisterFile.getValue(operands[0]) != RegisterFile.getValue(operands[1])) {
                     Globals.instructionSet.processBranch(operands[2]);
                  }
               }
            }));

      // dash (j)
      instructionList.add(
         new BasicInstruction("dash target",
            "Dash : jump unconditionally to statement at target address",
            BasicInstructionFormat.J_FORMAT,
            ENCODINGS.get("dash"),
            new SimulationCode() {
               public void simulate(ProgramStatement statement) throws ProcessingException {
                  int[] operands = statement.getOperands();
                  Globals.instructionSet.processJump(
                        (RegisterFile.getProgramCounter() & 0xF0000000) | (operands[0] << 2));
               }
            }));

      // rally (jal)  Call a subroutine
      instructionList.add(
         new BasicInstruction("rally target",
            "Rally : set $ra to the following statement, then jump to target address",
            BasicInstructionFormat.J_FORMAT,
            ENCODINGS.get("rally"),
            new SimulationCode() {
               public void simulate(ProgramStatement statement) throws ProcessingException {
                  int[] operands = statement.getOperands();
                  Globals.instructionSet.processReturnAddress(31);
                  Globals.instructionSet.processJump(
                        (RegisterFile.getProgramCounter() & 0xF0000000) | (operands[0] << 2));
               }
            }));

      // recover (jr)  Up-B: get back to the stage
      instructionList.add(
         new BasicInstruction("recover $t0",
            "Recover : jump to the address held in $t0",
            BasicInstructionFormat.R_FORMAT,
            ENCODINGS.get("recover"),
            new SimulationCode() {
               public void simulate(ProgramStatement statement) throws ProcessingException {
                  int[] operands = statement.getOperands();
                  Globals.instructionSet.processJump(RegisterFile.getValue(operands[0]));
               }
            }));

      // ================= I/O =================

      // taunt  Print the NUL-terminated string at a label
      instructionList.add(
         new BasicInstruction("taunt label",
            "Taunt : print the NUL-terminated string stored at label",
            BasicInstructionFormat.I_BRANCH_FORMAT,
            ENCODINGS.get("taunt"),
            new SimulationCode() {
               public void simulate(ProgramStatement statement) throws ProcessingException {
                  SystemIO.printString(readLabelString(statement));
               }
            }));

      // percent  Print a register as a damage percentage
      instructionList.add(
         new BasicInstruction("percent $t0",
            "Percent : print $t0 as a signed decimal followed by '%' and a newline",
            BasicInstructionFormat.R_FORMAT,
            ENCODINGS.get("percent"),
            new SimulationCode() {
               public void simulate(ProgramStatement statement) throws ProcessingException {
                  int[] operands = statement.getOperands();
                  SystemIO.printString(percentText(RegisterFile.getValue(operands[0])));
               }
            }));

      // scout  Read a signed decimal integer from the console
      instructionList.add(
         new BasicInstruction("scout $t0",
            "Scout : read a signed decimal integer from the console into $t0",
            BasicInstructionFormat.R_FORMAT,
            ENCODINGS.get("scout"),
            new SimulationCode() {
               public void simulate(ProgramStatement statement) throws ProcessingException {
                  int[] operands = statement.getOperands();
                  try {
                     RegisterFile.updateRegister(operands[0], SystemIO.readInteger(5));
                  } catch (NumberFormatException e) {
                     throw new ProcessingException(statement,
                           "invalid integer input (syscall 5)", Exceptions.SYSCALL_EXCEPTION);
                  }
               }
            }));

      // ko  Terminate the program normally
      instructionList.add(
         new BasicInstruction("ko",
            "KO : terminate the program normally",
            BasicInstructionFormat.R_FORMAT,
            ENCODINGS.get("ko"),
            new SimulationCode() {
               public void simulate(ProgramStatement statement) throws ProcessingException {
                  throw new ProcessingException(); // stops simulation without an error
               }
            }));
   }

   // =========================================================================================
   //  AUTOMATED SELF-TESTS  (no JUnit needed)
   //  java -cp out;Mars.jar mars.mips.instructions.customlangs.MiiBrawler1
   // =========================================================================================

   public static void main(String[] args) {
      System.exit(SelfTest.runAll() ? 0 : 1);
   }

   static class SelfTest {
      interface Body { void run() throws Exception; }

      private static int passed = 0, failed = 0;

      private static void check(String name, boolean ok) {
         if (ok) { passed++; System.out.println("PASS  " + name); }
         else    { failed++; System.out.println("FAIL  " + name); }
      }

      /** Passes only if the body throws exactly the expected type (invalid-input tests). */
      private static void expectThrows(String name, Class<? extends Throwable> type, Body body) {
         try {
            body.run();
            check(name + " (expected " + type.getSimpleName() + ", nothing thrown)", false);
         } catch (Throwable t) {
            check(name + " -> " + t.getClass().getSimpleName(), type.isInstance(t));
         }
      }

      static boolean runAll() {
         // T1  valid: jab / combo addition
         check("T1  add: 30+24=54 and -5+3=-2", add(30, 24) == 54 && add(-5, 3) == -2);

         // T2  INVALID: addition overflow (jab/combo)
         expectThrows("T2  add overflow MAX_VALUE+1", ArithmeticException.class,
               () -> add(Integer.MAX_VALUE, 1));
         expectThrows("T2b add overflow MIN_VALUE+(-1)", ArithmeticException.class,
               () -> add(Integer.MIN_VALUE, -1));

         // T3  valid + INVALID: guard subtraction
         check("T3  sub: 80-16=64", sub(80, 16) == 64);
         expectThrows("T3b sub overflow MIN_VALUE-1", ArithmeticException.class,
               () -> sub(Integer.MIN_VALUE, 1));

         // T4  valid: logic on the Program 1 values (80 and 16)
         check("T4  counter/feint/sidestep of 80,16 = 16/80/64",
               counter(80, 16) == 16 && feint(80, 16) == 80 && sidestep(80, 16) == 64);

         // T5  valid: shifts
         check("T5  smash 5<<2=20, recoil 80>>>4=5, recoil -1>>>28=15",
               smash(5, 2) == 20 && recoil(80, 4) == 5 && recoil(-1, 28) == 15);

         // T6  INVALID: shift amounts outside 0-31
         expectThrows("T6  smash shamt -1", IllegalArgumentException.class, () -> smash(1, -1));
         expectThrows("T6b recoil shamt 32", IllegalArgumentException.class, () -> recoil(1, 32));

         // T7  valid: reach is signed
         check("T7  reach 3<4=1, 4<3=0, 5<5=0, -1<1=1 (signed)",
               reach(3, 4) == 1 && reach(4, 3) == 0 && reach(5, 5) == 0 && reach(-1, 1) == 1);

         // T8  shotput: valid and INVALID immediates
         check("T8  shotput 0x1001 = 0x10010000", shotput(0x1001) == 0x10010000);
         expectThrows("T8b shotput 0x10000 (17 bits)", IllegalArgumentException.class,
               () -> shotput(0x10000));
         expectThrows("T8c shotput -1", IllegalArgumentException.class, () -> shotput(-1));

         // T9  grab/throw effective address (sign-extended offset)
         check("T9  effective address +12, -4 and 0x8000 sign extension",
               effectiveAddress(0x10010000, 12) == 0x1001000C
            && effectiveAddress(0x10010010, -4) == 0x1001000C
            && effectiveAddress(0x10010000, 0x8000) == 0x10010000 - 32768);

         // T10 INVALID: misaligned word access and required message text
         check("T10 aligned address gives no error", alignmentError(0x10010000, false) == null);
         check("T10b misaligned load message",
               "load address not aligned to word boundary 0x10010001"
                     .equals(alignmentError(0x10010001, false)));
         check("T10c misaligned store message",
               "store address not aligned to word boundary 0x10010002"
                     .equals(alignmentError(0x10010002, true)));

         // T11 taunt string collection, plus INVALID (unterminated) string
         final byte[] ok = { 'K', 'O', '!', 0, 'x' };
         try {
            check("T11 taunt reads \"KO!\" and stops at NUL",
                  "KO!".equals(collectCString(a -> ok[a], 0)));
         } catch (Exception e) { check("T11 taunt (unexpected " + e + ")", false); }
         final byte[] unterminated = { 'K', 'O' };
         expectThrows("T11b taunt string with no NUL byte", IllegalStateException.class,
               () -> collectCString(a -> {
                  if (a >= unterminated.length) throw new IllegalStateException("read past end");
                  return unterminated[a];
               }, 0));

         // T12 percent output format
         check("T12 percent text 48 -> \"48%\\n\", -5 -> \"-5%\\n\"",
               "48%\n".equals(percentText(48)) && "-5%\n".equals(percentText(-5)));

         // T13 every encoding is well formed
         boolean allValid = true;
         for (Map.Entry<String, String> e : ENCODINGS.entrySet()) {
            String problem = validateEncoding(e.getValue());
            if (problem != null) { allValid = false; System.out.println("      " + e.getKey() + ": " + problem); }
         }
         check("T13 all " + ENCODINGS.size() + " encodings are 32 valid bits", allValid);

         // T14 the encoding validator rejects INVALID encodings
         check("T14 validator rejects short encoding", validateEncoding("000000 00000") != null);
         check("T14b validator rejects illegal character",
               validateEncoding("00000z 00000 00000 00000 00000 000000") != null);
         check("T14c validator rejects 33-bit encoding",
               validateEncoding("000000 00000 00000 00000 00000 0000000") != null);

         // T15 no two instructions have ambiguous encodings
         boolean noConflicts = true;
         List<String> names = new ArrayList<String>(ENCODINGS.keySet());
         for (int i = 0; i < names.size(); i++)
            for (int j = i + 1; j < names.size(); j++)
               if (encodingsConflict(ENCODINGS.get(names.get(i)), ENCODINGS.get(names.get(j)))) {
                  noConflicts = false;
                  System.out.println("      conflict: " + names.get(i) + " vs " + names.get(j));
               }
         check("T15 no two encodings conflict", noConflicts);
         check("T15b conflict detector flags identical encodings",
               encodingsConflict(ENCODINGS.get("jab"), ENCODINGS.get("jab")));

         // T16 populate() builds the full, unique instruction set
         MiiBrawler1 lang = new MiiBrawler1();
         ArrayList<BasicInstruction> built = new ArrayList<BasicInstruction>();
         lang.addCustomInstructions(built);
         Set<String> unique = new HashSet<String>();
         for (BasicInstruction bi : built) unique.add(bi.getName());
         check("T16 populate() builds " + ENCODINGS.size() + " instructions",
               built.size() == ENCODINGS.size());
         check("T16b mnemonics are unique and match the encoding table",
               unique.size() == built.size() && unique.equals(ENCODINGS.keySet()));
         check("T16c at least 12 instructions", built.size() >= 12);
         check("T16d language has a name and description",
               lang.getName().length() > 0 && lang.getDescription().length() > 0);

         System.out.println();
         System.out.println("Passed: " + passed + "   Failed: " + failed);
         return failed == 0;
      }
   }
}
