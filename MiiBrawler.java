package mars.mips.instructions.customlangs;
import mars.simulator.*;
import mars.mips.hardware.*;
import mars.*;
import mars.util.*;
import mars.mips.instructions.*;

/**
 * BrawlerASM - a custom MARS language inspired by the Super Smash Bros. Ultimate Mii Brawler.
 *
 * Theme: registers hold damage percentages and hit counters; instructions are Brawler moves.
 *   Jab / Combo / Guard ........ arithmetic          Counter / Feint / Sidestep ... logic
 *   Smash / Recoil ............. shifts               Reach ....................... compare
 *   Clash / Onslaught / Dash ... branches and jumps   Rally / Recover ............. call / return
 *   Shot Put / Grab / Throw .... upper-imm, load, store
 *   Taunt / Percent / Scout / KO  console I/O and program exit
 *
 * Every arithmetic/logic/memory/control instruction keeps the opcode/funct of the MIPS
 * instruction it is derived from (see the reference card). I/O instructions use unused encodings.
 *
 * Build (from the MARS folder, Windows):
 *   javac -d out mars/mips/instructions/customlangs/MiiBrawler.java
 *   jar cf MiiBrawler.jar -C out .
 *   rmdir /S /Q out
 * Drop MiiBrawler.jar into the customlangs folder and pick it in the Language Switcher tool.
 */
public class MiiBrawler extends CustomAssembly {

   @Override
   public String getName() {
      return "Mii Brawler Assembly";
   }

   @Override
   public String getDescription() {
      return "Chain jabs, kicks and throws like the Smash Ultimate Mii Brawler";
   }

   // ---- helpers -------------------------------------------------------------------------

   private static boolean addOverflows(int a, int b, int r) {
      return (a >= 0 && b >= 0 && r < 0) || (a < 0 && b < 0 && r >= 0);
   }

   private static boolean subOverflows(int a, int b, int r) {
      return (a >= 0 && b < 0 && r < 0) || (a < 0 && b >= 0 && r >= 0);
   }

   /** Reads a NUL-terminated string starting at the address of the label in token 1. */
   private static String readLabelString(ProgramStatement statement) throws ProcessingException {
      String label = statement.getOriginalTokenList().get(1).getValue();
      int byteAddress = Globals.program.getLocalSymbolTable().getAddressLocalOrGlobal(label);
      if (byteAddress == -1) { // symbol not found
         throw new ProcessingException(statement, "taunt: label '" + label + "' is not defined",
               Exceptions.ADDRESS_EXCEPTION_LOAD);
      }
      StringBuilder sb = new StringBuilder();
      try {
         char ch = (char) Globals.memory.getByte(byteAddress);
         while (ch != 0) {
            sb.append(ch);
            byteAddress++;
            ch = (char) Globals.memory.getByte(byteAddress);
         }
      } catch (AddressErrorException e) {
         throw new ProcessingException(statement, e);
      }
      return sb.toString();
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
            "001000 sssss fffff tttttttttttttttt",
            new SimulationCode() {
               public void simulate(ProgramStatement statement) throws ProcessingException {
                  int[] operands = statement.getOperands();
                  int a = RegisterFile.getValue(operands[1]);
                  int b = operands[2] << 16 >> 16;
                  int sum = a + b;
                  if (addOverflows(a, b, sum)) {
                     throw new ProcessingException(statement, "arithmetic overflow",
                           Exceptions.ARITHMETIC_OVERFLOW_EXCEPTION);
                  }
                  RegisterFile.updateRegister(operands[0], sum);
               }
            }));

      // combo (add)  Chain two damage values: rd = rs + rt, traps on overflow
      instructionList.add(
         new BasicInstruction("combo $t0,$t1,$t2",
            "Combo : set $t0 to ($t1 plus $t2), trap on overflow",
            BasicInstructionFormat.R_FORMAT,
            "000000 sssss ttttt fffff 00000 100000",
            new SimulationCode() {
               public void simulate(ProgramStatement statement) throws ProcessingException {
                  int[] operands = statement.getOperands();
                  int a = RegisterFile.getValue(operands[1]);
                  int b = RegisterFile.getValue(operands[2]);
                  int sum = a + b;
                  if (addOverflows(a, b, sum)) {
                     throw new ProcessingException(statement, "arithmetic overflow",
                           Exceptions.ARITHMETIC_OVERFLOW_EXCEPTION);
                  }
                  RegisterFile.updateRegister(operands[0], sum);
               }
            }));

      // guard (sub)  Shield absorbs damage: rd = rs - rt, traps on overflow
      instructionList.add(
         new BasicInstruction("guard $t0,$t1,$t2",
            "Guard : set $t0 to ($t1 minus $t2), trap on overflow",
            BasicInstructionFormat.R_FORMAT,
            "000000 sssss ttttt fffff 00000 100010",
            new SimulationCode() {
               public void simulate(ProgramStatement statement) throws ProcessingException {
                  int[] operands = statement.getOperands();
                  int a = RegisterFile.getValue(operands[1]);
                  int b = RegisterFile.getValue(operands[2]);
                  int diff = a - b;
                  if (subOverflows(a, b, diff)) {
                     throw new ProcessingException(statement, "arithmetic overflow",
                           Exceptions.ARITHMETIC_OVERFLOW_EXCEPTION);
                  }
                  RegisterFile.updateRegister(operands[0], diff);
               }
            }));

      // ================= LOGIC =================

      // counter (and)
      instructionList.add(
         new BasicInstruction("counter $t0,$t1,$t2",
            "Counter : set $t0 to ($t1 bitwise-AND $t2)",
            BasicInstructionFormat.R_FORMAT,
            "000000 sssss ttttt fffff 00000 100100",
            new SimulationCode() {
               public void simulate(ProgramStatement statement) throws ProcessingException {
                  int[] operands = statement.getOperands();
                  RegisterFile.updateRegister(operands[0],
                        RegisterFile.getValue(operands[1]) & RegisterFile.getValue(operands[2]));
               }
            }));

      // feint (or)
      instructionList.add(
         new BasicInstruction("feint $t0,$t1,$t2",
            "Feint : set $t0 to ($t1 bitwise-OR $t2)",
            BasicInstructionFormat.R_FORMAT,
            "000000 sssss ttttt fffff 00000 100101",
            new SimulationCode() {
               public void simulate(ProgramStatement statement) throws ProcessingException {
                  int[] operands = statement.getOperands();
                  RegisterFile.updateRegister(operands[0],
                        RegisterFile.getValue(operands[1]) | RegisterFile.getValue(operands[2]));
               }
            }));

      // sidestep (xor)
      instructionList.add(
         new BasicInstruction("sidestep $t0,$t1,$t2",
            "Sidestep : set $t0 to ($t1 bitwise-XOR $t2)",
            BasicInstructionFormat.R_FORMAT,
            "000000 sssss ttttt fffff 00000 100110",
            new SimulationCode() {
               public void simulate(ProgramStatement statement) throws ProcessingException {
                  int[] operands = statement.getOperands();
                  RegisterFile.updateRegister(operands[0],
                        RegisterFile.getValue(operands[1]) ^ RegisterFile.getValue(operands[2]));
               }
            }));

      // smash (sll)
      instructionList.add(
         new BasicInstruction("smash $t0,$t1,10",
            "Smash : set $t0 to ($t1 shifted left by 5-bit shift amount)",
            BasicInstructionFormat.R_FORMAT,
            "000000 00000 sssss fffff ttttt 000000",
            new SimulationCode() {
               public void simulate(ProgramStatement statement) throws ProcessingException {
                  int[] operands = statement.getOperands();
                  RegisterFile.updateRegister(operands[0],
                        RegisterFile.getValue(operands[1]) << operands[2]);
               }
            }));

      // recoil (srl)
      instructionList.add(
         new BasicInstruction("recoil $t0,$t1,10",
            "Recoil : set $t0 to ($t1 shifted right logical by 5-bit shift amount)",
            BasicInstructionFormat.R_FORMAT,
            "000000 00000 sssss fffff ttttt 000010",
            new SimulationCode() {
               public void simulate(ProgramStatement statement) throws ProcessingException {
                  int[] operands = statement.getOperands();
                  RegisterFile.updateRegister(operands[0],
                        RegisterFile.getValue(operands[1]) >>> operands[2]);
               }
            }));

      // reach (slt)
      instructionList.add(
         new BasicInstruction("reach $t0,$t1,$t2",
            "Reach : set $t0 to 1 if $t1 is less than $t2 (signed), else 0",
            BasicInstructionFormat.R_FORMAT,
            "000000 sssss ttttt fffff 00000 101010",
            new SimulationCode() {
               public void simulate(ProgramStatement statement) throws ProcessingException {
                  int[] operands = statement.getOperands();
                  RegisterFile.updateRegister(operands[0],
                        (RegisterFile.getValue(operands[1]) < RegisterFile.getValue(operands[2])) ? 1 : 0);
               }
            }));

      // ================= MEMORY =================

      // shotput (lui)  Neutral-B: launch an immediate into the upper half of a register
      instructionList.add(
         new BasicInstruction("shotput $t0,100",
            "Shot Put : set high-order 16 bits of $t0 to immediate, low-order 16 bits to 0",
            BasicInstructionFormat.I_FORMAT,
            "001111 00000 fffff ssssssssssssssss",
            new SimulationCode() {
               public void simulate(ProgramStatement statement) throws ProcessingException {
                  int[] operands = statement.getOperands();
                  RegisterFile.updateRegister(operands[0], operands[1] << 16);
               }
            }));

      // grab (lw)
      instructionList.add(
         new BasicInstruction("grab $t0,-100($t1)",
            "Grab : set $t0 to contents of memory word at ($t1 plus signed 16-bit offset)",
            BasicInstructionFormat.I_FORMAT,
            "100011 ttttt fffff ssssssssssssssss",
            new SimulationCode() {
               public void simulate(ProgramStatement statement) throws ProcessingException {
                  int[] operands = statement.getOperands();
                  try {
                     RegisterFile.updateRegister(operands[0],
                           Globals.memory.getWord(RegisterFile.getValue(operands[2]) + (operands[1] << 16 >> 16)));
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
            "101011 ttttt fffff ssssssssssssssss",
            new SimulationCode() {
               public void simulate(ProgramStatement statement) throws ProcessingException {
                  int[] operands = statement.getOperands();
                  try {
                     Globals.memory.setWord(
                           RegisterFile.getValue(operands[2]) + (operands[1] << 16 >> 16),
                           RegisterFile.getValue(operands[0]));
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
            "000100 fffff sssss tttttttttttttttt",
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
            "000101 fffff sssss tttttttttttttttt",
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
            "000010 ffffffffffffffffffffffffff",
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
            "000011 ffffffffffffffffffffffffff",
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
            "000000 fffff 00000 00000 00000 001000",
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
            "110000 00000 00000 ffffffffffffffff",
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
            "000000 fffff 00000 00000 00000 110010",
            new SimulationCode() {
               public void simulate(ProgramStatement statement) throws ProcessingException {
                  int[] operands = statement.getOperands();
                  SystemIO.printString(RegisterFile.getValue(operands[0]) + "%\n");
               }
            }));

      // scout  Read a signed decimal integer from the console
      instructionList.add(
         new BasicInstruction("scout $t0",
            "Scout : read a signed decimal integer from the console into $t0",
            BasicInstructionFormat.R_FORMAT,
            "000000 fffff 00000 00000 00000 110011",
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
            "000000 00000 00000 00000 00000 110100",
            new SimulationCode() {
               public void simulate(ProgramStatement statement) throws ProcessingException {
                  throw new ProcessingException(); // stops simulation without an error
               }
            }));
   }
}
