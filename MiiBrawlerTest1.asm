.data
	message: .asciiz "Jab, jab, cross!\n”
.text
main: 
	taunt message
	jab $t0, $zero, 3
	jab $t0, $t0, 3
	jab $t0, $t0, 10
	smash $t1, $t0, 2
	combo $t2, $t0, $t1
	percent $t2
	guard $t3, $t2, $t0
	percent $3
	counter $t4, $t2, $t0
	percent $t4
	feint $t5, $t2, $t0
	percent $t5
	sidestep $t6, $t2, $t0
	percent $t6
	recoil $t7, $t2, 4
	percent $t7
	ko
