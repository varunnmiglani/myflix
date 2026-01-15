package com.myflix

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.runApplication

@SpringBootApplication class MyFlixApplication

fun main(args: Array<String>) {
    runApplication<MyFlixApplication>(*args)
}
