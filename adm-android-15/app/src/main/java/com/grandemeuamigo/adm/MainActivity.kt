
package com.grandemeuamigo.adm

import android.os.Bundle
import android.text.InputType
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ServerValue
import com.google.firebase.database.ValueEventListener

class MainActivity : AppCompatActivity() {

    private lateinit var auth: FirebaseAuth
    private lateinit var content: LinearLayout
    private lateinit var status: TextView

    private var devicesRef: DatabaseReference? = null
    private var devicesListener: ValueEventListener? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        FirebaseApp.initializeApp(this)
        auth = FirebaseAuth.getInstance()

        buildLogin()
    }

    private fun buildLogin() {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 36, 36, 36)
        }

        layout.addView(TextView(this).apply {
            text = "Grande Meu Amigo\nPAINEL ADM"
            textSize = 25f
        })

        layout.addView(TextView(this).apply {
            text = "Entra com a mesma conta Firebase usada no AGENTE do telefone autorizado."
            setPadding(0, 16, 0, 16)
        })

        val email = EditText(this).apply {
            hint = "Email"
            isSingleLine = true
            inputType = InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
        }

        val password = EditText(this).apply {
            hint = "Palavra-passe"
            isSingleLine = true
            inputType = InputType.TYPE_CLASS_TEXT or
                    InputType.TYPE_TEXT_VARIATION_PASSWORD
        }

        status = TextView(this).apply {
            text = "Estado: desligado"
            setPadding(0, 12, 0, 12)
        }

        layout.addView(email)
        layout.addView(password)

        layout.addView(button("Entrar") {
            val e = email.text.toString().trim()
            val p = password.text.toString()

            if (e.isBlank() || p.isBlank()) {
                show("Introduz email e palavra-passe.")
            } else {
                auth.signInWithEmailAndPassword(e, p)
                    .addOnSuccessListener {
                        show("Sessão iniciada.")
                        showDashboard()
                    }
                    .addOnFailureListener {
                        show("Falha no acesso: ${it.localizedMessage}")
                    }
            }
        })

        layout.addView(status)
        setContentView(layout)
    }

    private fun showDashboard() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(28, 28, 28, 28)
        }

        root.addView(TextView(this).apply {
            text = "Grande Meu Amigo — ADM"
            textSize = 24f
        })

        status = TextView(this).apply {
            text = "A carregar dispositivos..."
            setPadding(0, 12, 0, 12)
        }

        root.addView(status)

        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        root.addView(content)

        root.addView(button("Atualizar lista") {
            attachDevices()
        })

        root.addView(button("Terminar sessão") {
            devicesRef?.let { ref ->
                devicesListener?.let { listener ->
                    ref.removeEventListener(listener)
                }
            }

            devicesRef = null
            devicesListener = null

            auth.signOut()
            buildLogin()
        })

        setContentView(ScrollView(this).apply {
            addView(root)
        })

        attachDevices()
    }

    private fun attachDevices() {
        val uid = auth.currentUser?.uid ?: return

        devicesRef?.let { ref ->
            devicesListener?.let { listener ->
                ref.removeEventListener(listener)
            }
        }

        val ref = FirebaseDatabase.getInstance()
            .reference
            .child("users")
            .child(uid)
            .child("devices")

        val listener = object : ValueEventListener {

            override fun onDataChange(snapshot: DataSnapshot) {
                content.removeAllViews()

                if (!snapshot.exists()) {
                    status.text =
                        "Ainda não há dispositivos. Instala o AGENTE, inicia sessão e sincroniza."
                    return
                }

                status.text =
                    "Dispositivos encontrados: ${snapshot.childrenCount}"

                snapshot.children.forEach { device ->

                    val id = device.key ?: return@forEach

                    val name = device.child("name")
                        .getValue(String::class.java)
                        ?: "Dispositivo Android"

                    val battery = device.child("battery")
                        .getValue(Int::class.java) ?: -1

                    val charging = device.child("charging")
                        .getValue(Boolean::class.java) ?: false

                    val network = device.child("network")
                        .getValue(String::class.java)
                        ?: "desconhecida"

                    val seen = device.child("lastSeen")
                        .getValue(Long::class.java) ?: 0L

                    val card = LinearLayout(this@MainActivity).apply {
                        orientation = LinearLayout.VERTICAL
                        setPadding(12, 12, 12, 20)
                    }

                    card.addView(TextView(this@MainActivity).apply {
                        text = """
                            $name
                            ID: $id
                            Bateria: ${if (battery >= 0) "$battery%" else "—"}
                            Estado: ${if (charging) "A carregar" else "Não está a carregar"}
                            Rede: $network
                            Última sincronização: ${
                                if (seen > 0)
                                    java.text.DateFormat
                                        .getDateTimeInstance()
                                        .format(java.util.Date(seen))
                                else "—"
                            }
                        """.trimIndent()
                    })

                    card.addView(button("Pedir partilha de fotos/vídeos") {
                        createShareRequest(id)
                    })

                    card.addView(button("Ver ficheiros partilhados") {
                        showSharedMedia(id, device.child("sharedMedia"))
                    })

                    content.addView(card)
                }
            }

            override fun onCancelled(error: DatabaseError) {
                show("Erro ao consultar Firebase: ${error.message}")
            }
        }

        devicesRef = ref
        devicesListener = listener

        ref.addValueEventListener(listener)
    }

    private fun createShareRequest(deviceId: String) {
        val uid = auth.currentUser?.uid ?: return

        val ref = FirebaseDatabase.getInstance()
            .reference
            .child("users")
            .child(uid)
            .child("devices")
            .child(deviceId)
            .child("shareRequests")
            .push()

        ref.setValue(
            mapOf(
                "status" to "pending",
                "requestedAt" to ServerValue.TIMESTAMP,
                "requestedBy" to "ADM",
                "description" to
                    "O ADM solicita ao proprietário que escolha fotografias/vídeos para partilhar."
            )
        ).addOnSuccessListener {
            show(
                "Pedido enviado. O proprietário precisa abrir o AGENTE e aprovar escolhendo os itens."
            )
        }.addOnFailureListener {
            show("Não foi possível enviar pedido: ${it.localizedMessage}")
        }
    }

    private fun showSharedMedia(
        deviceId: String,
        media: DataSnapshot
    ) {
        content.removeAllViews()

        content.addView(TextView(this).apply {
            text = "Itens partilhados deste aparelho"
            textSize = 20f
        })

        if (!media.exists()) {
            content.addView(TextView(this).apply {
                text = "Ainda não há ficheiros partilhados."
            })
            content.addView(button("Voltar à lista") {
                attachDevices()
            })
            return
        }

        media.children.forEach { request ->

            request.children.forEach itemLoop@{ item ->

                val url = item.child("url")
                    .getValue(String::class.java)
                    ?: return@itemLoop

                val type = item.child("type")
                    .getValue(String::class.java)
                    ?: "ficheiro"

                val name = item.child("name")
                    .getValue(String::class.java)
                    ?: "Media"

                content.addView(TextView(this).apply {
                    text = "$type · $name\n$url"
                    setTextIsSelectable(true)
                    setPadding(0, 10, 0, 10)
                })
            }
        }

        content.addView(button("Voltar à lista") {
            attachDevices()
        })
    }

    private fun button(
        label: String,
        action: () -> Unit
    ): Button {
        return Button(this).apply {
            text = label
            isAllCaps = false
            setOnClickListener {
                action()
            }
        }
    }

    private fun show(message: String) {
        status.text = "Estado: $message"
    }

    override fun onDestroy() {
        devicesRef?.let { ref ->
            devicesListener?.let { listener ->
                ref.removeEventListener(listener)
            }
        }

        super.onDestroy()
    }
}
