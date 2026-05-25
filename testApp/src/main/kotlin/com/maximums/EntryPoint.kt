package com.maximums

import com.maximums.annotations.LogKCP

@LogKCP
fun myTestFunction() {
    println("My test println")
}

fun main(args: Array<out String>) {
    myTestFunction()
}