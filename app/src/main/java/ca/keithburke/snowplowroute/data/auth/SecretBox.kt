package ca.keithburke.snowplowroute.data.auth

interface SecretBox {
    fun encrypt(plainText: String): String
    fun decrypt(payload: String): String
}

class XorSecretBox(private val key: String = "test-key") : SecretBox {
    override fun encrypt(plainText: String): String =
        plainText.mapIndexed { index, char ->
            (char.code xor key[index % key.length].code).toChar()
        }.joinToString("")

    override fun decrypt(payload: String): String = encrypt(payload)
}
