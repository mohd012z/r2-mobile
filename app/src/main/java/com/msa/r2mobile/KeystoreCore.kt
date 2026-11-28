package com.msa.r2mobile
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

object KeystoreCore {
    private const val alias = "msa.memory.v1"
    private fun store() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    @Synchronized private fun key(create: Boolean): SecretKey {
        val existing = store().getKey(alias,null)
        if(existing != null) return existing as SecretKey
        check(create) { "Key unavailable" }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setKeySize(256).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setRandomizedEncryptionRequired(true).build())
        }.generateKey()
    }
    fun encrypt(data: ByteArray, recordId: String): ByteArray {
        require(data.size<=131072 && recordId.length in 1..128)
        val c=Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.ENCRYPT_MODE,key(true))
        c.updateAAD(("msa:v1:"+recordId).toByteArray(Charsets.UTF_8)); require(c.iv.size==12)
        return byteArrayOf(1)+c.iv+c.doFinal(data)
    }
    fun decrypt(blob: ByteArray, recordId: String): ByteArray {
        require(blob.size in 29..131101 && blob[0]==1.toByte() && recordId.length in 1..128)
        val c=Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.DECRYPT_MODE,key(false),GCMParameterSpec(128,blob.copyOfRange(1,13)))
        c.updateAAD(("msa:v1:"+recordId).toByteArray(Charsets.UTF_8)); return c.doFinal(blob,13,blob.size-13)
    }
}