package org.flowseal.tgwsproxy

import android.app.Application
import android.widget.Toast

/** Base of the parts [MainViewModel] is made of. */
internal abstract class Controller(protected val ctx: Application) {
    protected fun str(id: Int, vararg a: Any): String = ctx.getString(id, *a)
    protected fun toast(id: Int, vararg a: Any) =
        Toast.makeText(ctx, str(id, *a), Toast.LENGTH_SHORT).show()
}
