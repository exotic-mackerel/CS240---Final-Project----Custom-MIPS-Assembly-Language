.data
	hit: .word 24
	helicopterKick: .asciiz "Helicopter Kick total:\n”
	koMessage: .asciiz "KO range!\n”
.text
main:
	shotput $s0, 0x1001
	grab $t0, 0($s0)
	rally boost
	throw $t0, 0($s0)
	grab $t1, 0($s0)
	taunt helicopterKick 
	percent $t1 
	jab $t2, $zero, 40
	reach $t3, $t1, $t2
	onslaught $t3, $zero, end
	taunt koMessage
end:
	ko
boost: 
	smash $t0, $t0, 1
	recover $ra

# Output:
#	Helicopter Kick total:
#	48%
#	KO range!