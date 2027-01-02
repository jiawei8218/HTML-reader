package com.example.htmlreader

import android.net.Uri
import androidx.core.content.FileProvider

/**
 * 默认 FileProvider 会按 .html 后缀把 provider MIME 回报为 text/html，
 * 部分接收方（尤其是微信）读取 provider MIME 后会当成网页而不是文件。
 * 统一固定为二进制附件类型，保证按原文件发送。
 */
class ShareFileProvider : FileProvider() {
    override fun getType(uri: Uri): String = DocFileActions.SHARE_FILE_MIME
}
