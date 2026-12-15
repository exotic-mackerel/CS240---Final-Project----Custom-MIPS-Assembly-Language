.data
	onlaughtMessage: .asciiz "Onslaught hits? “
	damage: .asciiz "Damage dealt: \n”
.text 
main:
	taunt onlaughtMessage
	scout $s0
	jab $t0, $zero, 0
	jab $t1, $zero, 0
loop:
	jab $t0, $t0, 4
	jab $t1, $t1, 1
	onslaught $t1, $s0, loop
	taunt damage
	percent $t0
	ko
