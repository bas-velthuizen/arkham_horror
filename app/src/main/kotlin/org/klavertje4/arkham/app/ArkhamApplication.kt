package org.klavertje4.arkham.app

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.runApplication

@SpringBootApplication
class ArkhamApplication

fun main(args: Array<String>) {
    runApplication<ArkhamApplication>(*args)
}
