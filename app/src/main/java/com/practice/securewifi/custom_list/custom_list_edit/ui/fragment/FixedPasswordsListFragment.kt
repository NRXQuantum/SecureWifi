package com.practice.securewifi.custom_list.custom_list_edit.ui.fragment

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.text.SpannableStringBuilder
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DimenRes
import androidx.core.text.bold
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.DividerItemDecoration
import com.practice.securewifi.R
import com.practice.securewifi.core.extensions.collectOnStarted
import com.practice.securewifi.core.extensions.setViewsThatHideKeyboardOnClick
import com.practice.securewifi.custom_list.custom_list_edit.ui.adapter.FixedPasswordsAdapter
import com.practice.securewifi.custom_list.custom_list_edit.ui.adapter.PasswordTypesPagerAdapter
import com.practice.securewifi.custom_list.custom_list_edit.util.PasswordTxtParser
import com.practice.securewifi.custom_list.custom_list_edit.viewmodel.FixedPasswordsListViewModel
import com.practice.securewifi.databinding.FragmentFixedPasswordsListBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.androidx.viewmodel.ext.android.viewModel
import org.koin.core.parameter.parametersOf
import java.io.IOException

class FixedPasswordsListFragment : BaseViewPagerFragment() {

    private var _binding: FragmentFixedPasswordsListBinding? = null
    private val binding get() = _binding!!

    private val listName by lazy { arguments?.getString(PasswordTypesPagerAdapter.PASSWORD_LIST_NAME_KEY) }

    private val isListEditable by lazy { arguments?.getBoolean(PasswordTypesPagerAdapter.IS_LIST_EDITABLE_KEY) }

    private val viewModel: FixedPasswordsListViewModel by viewModel { parametersOf(listName) }

    private val selectTxtLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            importPasswordsFromUri(uri)
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentFixedPasswordsListBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val onDeleteClickListener: (String) -> Unit = { password ->
            viewModel.onDeletePasswordFromList(password)
        }
        isListEditable?.let { isListEditable ->
            val adapter = FixedPasswordsAdapter(onDeleteClickListener, isListEditable)
            binding.passwordList.adapter = adapter
            binding.passwordList.addItemDecoration(
                DividerItemDecoration(
                    context,
                    DividerItemDecoration.VERTICAL
                )
            )
            viewModel.fixedPasswordsList.collectOnStarted(lifecycleScope, lifecycle) { passwordList ->
                val s = SpannableStringBuilder()
                    .append(getString(R.string.amount_of_fixed_passwords))
                    .bold { append(passwordList.size.toString()) }
                binding.amountOfFixedPasswords.text = s
                adapter.submitList(passwordList)
            }
            binding.buttonAdd.setOnClickListener {
                viewModel.onAddNewPasswordToList(binding.newPasswordEditText.text.toString())
                clearNewPasswordEditText()
            }
            binding.importTxtButton.setOnClickListener {
                selectTxtLauncher.launch(arrayOf("text/plain", "text/*", "*/*"))
            }
            if (!isListEditable) {
                binding.addPasswordLayout.isVisible = false
                binding.importTxtButton.isVisible = false
                // set bottom padding of textview to 0
                binding.amountOfFixedPasswords.setPadding(
                    binding.amountOfFixedPasswords.paddingLeft,
                    binding.amountOfFixedPasswords.paddingTop,
                    binding.amountOfFixedPasswords.paddingRight,
                    getDimenInPx(R.dimen.padding_small)
                )
            }

            setViewsThatHideKeyboardOnClick(listOf(binding.root))
        }
        super.onViewCreated(view, savedInstanceState)
    }

    private fun getDimenInPx(@DimenRes dimenRes: Int): Int {
        return resources.getDimensionPixelSize(dimenRes)
    }

    private fun clearNewPasswordEditText() {
        binding.newPasswordEditText.setText("")
    }

    private fun importPasswordsFromUri(uri: Uri) {
        val appContext = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    val content = readTextFromUri(appContext, uri)
                    if (content.length > PasswordTxtParser.MAX_FILE_CHARS) {
                        ImportResult.Error
                    } else {
                        ImportResult.Success(PasswordTxtParser.parse(content))
                    }
                } catch (e: IOException) {
                    ImportResult.Error
                } catch (e: SecurityException) {
                    ImportResult.Error
                }
            }
            when (result) {
                is ImportResult.Error -> {
                    Toast.makeText(appContext, R.string.import_from_txt_error, Toast.LENGTH_LONG)
                        .show()
                }
                is ImportResult.Success -> {
                    if (result.passwords.isEmpty()) {
                        Toast.makeText(
                            appContext,
                            R.string.import_from_txt_empty,
                            Toast.LENGTH_LONG
                        ).show()
                    } else {
                        val addedCount = viewModel.importPasswords(result.passwords)
                        val messageRes = if (addedCount > 0) {
                            R.string.import_from_txt_added
                        } else {
                            R.string.import_from_txt_no_new
                        }
                        val message = if (addedCount > 0) {
                            appContext.getString(messageRes, addedCount)
                        } else {
                            appContext.getString(messageRes)
                        }
                        Toast.makeText(appContext, message, Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
    }

    private fun readTextFromUri(context: Context, uri: Uri): String {
        val inputStream = context.contentResolver.openInputStream(uri)
            ?: throw IOException("Cannot open the selected file")
        return inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
            val builder = StringBuilder()
            val buffer = CharArray(8192)
            var totalChars = 0
            while (true) {
                val read = reader.read(buffer)
                if (read < 0) break
                totalChars += read
                if (totalChars > PasswordTxtParser.MAX_FILE_CHARS) {
                    break
                }
                builder.append(buffer, 0, read)
            }
            builder.toString()
        }
    }

    private sealed class ImportResult {
        data class Success(val passwords: List<String>) : ImportResult()
        object Error : ImportResult()
    }

    override fun onPause() {
        makeViewAppear(binding.cover)
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        binding.root.requestLayout()
        lifecycleScope.launch(Dispatchers.Main) {
            delay(50)
            fadeViewOut(binding.cover)
        }
    }

    override fun onDestroy() {
        _binding = null
        super.onDestroy()
    }
}