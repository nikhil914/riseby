package io.github.nikhil914.riseby.core

import kotlin.random.Random

enum class Difficulty { EASY, MEDIUM, HARD }

data class MathProblem(val text: String, val answer: Int)

class ChallengeGenerator(private val random: Random = Random.Default) {

    fun next(difficulty: Difficulty): MathProblem = when (difficulty) {
        Difficulty.EASY -> {
            val a = random.nextInt(2, 10)
            val b = random.nextInt(10, 50)
            MathProblem("$a + $b", a + b)
        }
        Difficulty.MEDIUM -> when (random.nextInt(3)) {
            0 -> {
                val a = random.nextInt(12, 90)
                val b = random.nextInt(12, 90)
                MathProblem("$a + $b", a + b)
            }
            1 -> {
                val a = random.nextInt(40, 99)
                val b = random.nextInt(11, a)
                MathProblem("$a − $b", a - b)
            }
            else -> {
                val a = random.nextInt(3, 10)
                val b = random.nextInt(11, 30)
                MathProblem("$a × $b", a * b)
            }
        }
        Difficulty.HARD -> {
            val a = random.nextInt(12, 40)
            val b = random.nextInt(3, 10)
            val c = random.nextInt(11, 99)
            MathProblem("$a × $b + $c", a * b + c)
        }
    }
}
