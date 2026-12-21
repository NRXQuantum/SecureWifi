package com.practice.securewifi

import com.practice.securewifi.custom_list.custom_list_edit.repository.FixedPasswordsListRepository
import com.practice.securewifi.custom_list.custom_list_edit.util.PasswordTxtParser
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class PasswordTxtImportTest {

    @Test
    fun parsesOnePasswordPerLineAndIgnoresEmptyLines() {
        val content = "password1\n\n  password2  \r\npassword3\r\n"
        assertEquals(
            listOf("password1", "password2", "password3"),
            PasswordTxtParser.parse(content)
        )
    }

    @Test
    fun removesDuplicatesAndBom() {
        val content = "\uFEFFsecret\nsecret\n123456\nsecret\n"
        assertEquals(
            listOf("secret", "123456"),
            PasswordTxtParser.parse(content)
        )
    }

    @Test
    fun respectsMaximumPasswordsLimit() {
        val content = "one\ntwo\nthree\nfour\n"
        assertEquals(listOf("one", "two"), PasswordTxtParser.parse(content, maxPasswords = 2))
    }

    @Test
    fun repositoryAddsImportedPasswordsWithoutDuplicates() = runBlocking {
        val repository = FixedPasswordsListRepository()
        repository.addPasswordToList("existing")

        val added = repository.addPasswordsToList(listOf("existing", "new1", "new1", "new2"))

        assertEquals(2, added)
        assertEquals(
            listOf("existing", "new1", "new2"),
            repository.passwordList.value
        )

        val secondImport = repository.addPasswordsToList(listOf("new1", "new2"))
        assertEquals(0, secondImport)
        assertEquals(listOf("existing", "new1", "new2"), repository.passwordList.value)
    }
}
