package com.obsidian.call

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.CallLog
import android.provider.ContactsContract
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import java.text.DateFormat
import java.util.Date

private data class PhoneContact(val name:String, val number:String, val vip:Boolean=false)
private data class RecentCall(val name:String, val number:String, val type:String, val date:Long)
private enum class Screen { Dialpad, Recents, Contacts, Search }

class MainActivity : ComponentActivity() {
    override fun onCreate(state: Bundle?) { super.onCreate(state); setContent { ObsidianNativeApp() } }
}

@Composable private fun ObsidianNativeApp() {
    val context = LocalContext.current
    val dark = isSystemInDarkTheme()
    val scheme = if (android.os.Build.VERSION.SDK_INT >= 31) {
        if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else if (dark) darkColorScheme() else lightColorScheme()
    var contacts by remember { mutableStateOf(emptyList<PhoneContact>()) }
    var recents by remember { mutableStateOf(emptyList<RecentCall>()) }
    var refresh by remember { mutableIntStateOf(0) }
    var settingsOpen by remember { mutableStateOf(false) }
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { refresh++ }
    LaunchedEffect(refresh) {
        if (has(context, Manifest.permission.READ_CONTACTS)) contacts = readContacts(context)
        if (has(context, Manifest.permission.READ_CALL_LOG)) recents = readRecents(context)
    }
    MaterialTheme(colorScheme = scheme) {
        val ask = { permissions.launch(arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.READ_CALL_LOG, Manifest.permission.CALL_PHONE)) }
        if (settingsOpen) SettingsSheet({ settingsOpen = false }, scheme) else MainShell(contacts, recents, ask, scheme)
    }
}

@Composable private fun MainShell(contacts:List<PhoneContact>, recents:List<RecentCall>, ask:()->Unit, scheme:ColorScheme) {
    var screen by remember { mutableStateOf(Screen.Dialpad) }
    var number by remember { mutableStateOf("") }
    var search by remember { mutableStateOf("") }
    var settings by remember { mutableStateOf(false) }
    val context = LocalContext.current
    fun call(raw:String) {
        val n = raw.trim(); if (n.isBlank()) return
        val action = if (has(context, Manifest.permission.CALL_PHONE)) Intent.ACTION_CALL else Intent.ACTION_DIAL
        context.startActivity(Intent(action, Uri.parse("tel:${Uri.encode(n)}")))
    }
    Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(scheme.primary.copy(.18f), scheme.background, scheme.background)))) {
        Column(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
            Box(Modifier.fillMaxWidth().height(65.dp), contentAlignment = Alignment.BottomStart) { IconButton(onClick={settings=true}) { Icon(Icons.Default.Menu, "Settings") } }
            when(screen) {
                Screen.Dialpad -> Dialpad(number, contacts, { number += it }, { if(number.isNotEmpty()) number=number.dropLast(1) }, { call(number) }, scheme)
                Screen.Recents -> ListPage("Recents", "Tap a number to call", recents.filter { search.isBlank() || it.name.contains(search,true) || it.number.contains(search) }, { search=it }, { call(it.number) }, scheme)
                Screen.Contacts -> ContactsPage(contacts, search, {search=it}, ::call, ask, scheme)
                Screen.Search -> SearchPage(search, {search=it}, contacts, recents, ::call, scheme)
            }
        }
        NativeDock(screen, { screen=it }, Modifier.align(Alignment.BottomCenter), scheme)
    }
}

@Composable private fun Dialpad(number:String, contacts:List<PhoneContact>, add:(String)->Unit, del:()->Unit, call:()->Unit, c:ColorScheme) {
    val matches = if(number.isBlank()) emptyList() else contacts.filter { it.number.filter(Char::isDigit).contains(number.filter(Char::isDigit)) || it.name.contains(number,true) }.take(3)
    Column(Modifier.fillMaxSize().padding(bottom=105.dp), verticalArrangement=Arrangement.Bottom) {
        Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement=Arrangement.Bottom) { matches.forEach { m -> Suggestion(m,{add(m.number)}) } }
        Row(Modifier.fillMaxWidth().height(64.dp), verticalAlignment=Alignment.CenterVertically, horizontalArrangement=Arrangement.Center) { Text(number, fontSize=30.sp, color=c.onBackground, textAlign=TextAlign.Center); if(number.isNotEmpty()) IconButton(onClick=del){Icon(Icons.Default.Backspace,"Delete")} }
        val keys=listOf("1" to "","2" to "ABC","3" to "DEF","4" to "GHI","5" to "JKL","6" to "MNO","7" to "PQRS","8" to "TUV","9" to "WXYZ","*" to "","0" to "+","#" to "")
        keys.chunked(3).forEach { row -> Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.spacedBy(18.dp)){ row.forEach{(n,l)-> Key(n,l,{add(n)},Modifier.weight(1f),c) } } }
        Row(Modifier.fillMaxWidth().padding(top=14.dp), horizontalArrangement=Arrangement.Center){ Box(Modifier.size(76.dp).clip(CircleShape).background(c.primary).clickable{call()},Alignment.Center){Icon(Icons.Default.Call,"Call",tint=c.onPrimary)}}
    }
}

@Composable private fun Suggestion(m:PhoneContact, click:()->Unit) { Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable{click()}.background(MaterialTheme.colorScheme.surface.copy(.42f)).padding(11.dp), verticalAlignment=Alignment.CenterVertically){ Avatar(m.name); Column{Text(m.name,fontSize=13.sp);Text(m.number,fontSize=11.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)} } }
@Composable private fun Key(n:String, letters:String, click:()->Unit, modifier:Modifier, c:ColorScheme){ Column(modifier.padding(vertical=5.dp).aspectRatio(1f).clip(CircleShape).background(c.surface.copy(.45f)).clickable{click()},horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){Text(n,fontSize=26.sp);Text(letters,fontSize=8.sp,color=c.onSurfaceVariant,letterSpacing=2.sp)} }

@Composable private fun ListPage(title:String, hint:String, rows:List<RecentCall>, search:(String)->Unit, call:(RecentCall)->Unit,c:ColorScheme){
    Column(Modifier.fillMaxSize().padding(bottom=105.dp)) {
        Header(title,c)
        OutlinedTextField("",{search(it)},Modifier.fillMaxWidth(),placeholder={Text(hint)},singleLine=true,shape=RoundedCornerShape(18.dp))
        LazyColumn { items(rows) { r ->
            Row(Modifier.fillMaxWidth().clickable{call(r)}.padding(vertical=15.dp),verticalAlignment=Alignment.CenterVertically) {
                Avatar(r.name); Column(Modifier.weight(1f)){ Text(r.name); Text("${r.number} · ${r.type}",fontSize=12.sp,color=c.onSurfaceVariant) }
                Text(DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(r.date)),fontSize=11.sp,color=c.onSurfaceVariant)
            }
        } }
    }
}
@Composable private fun ContactsPage(rows:List<PhoneContact>,q:String,search:(String)->Unit,call:(String)->Unit,ask:()->Unit,c:ColorScheme){
    Column(Modifier.fillMaxSize().padding(bottom=105.dp)) {
        Header("Contacts",c)
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){ OutlinedTextField(q,search,Modifier.weight(1f),placeholder={Text("Search contacts")},singleLine=true,shape=RoundedCornerShape(18.dp)); IconButton(onClick=ask){Icon(Icons.Default.Refresh,"Load contacts")} }
        LazyColumn { items(rows.filter{q.isBlank()||it.name.contains(q,true)||it.number.contains(q)}) { x ->
            Row(Modifier.fillMaxWidth().clickable{call(x.number)}.padding(vertical=12.dp),verticalAlignment=Alignment.CenterVertically){ Avatar(x.name); Column(Modifier.weight(1f)){Text(x.name);Text(x.number,fontSize=12.sp,color=c.onSurfaceVariant)}; Icon(Icons.Default.Call,"Call",tint=c.primary) }
        } }
    }
}
@Composable private fun SearchPage(q:String,search:(String)->Unit,contacts:List<PhoneContact>,recents:List<RecentCall>,call:(String)->Unit,c:ColorScheme){
    val results=contacts.filter{it.name.contains(q,true)||it.number.contains(q)}
    Column(Modifier.fillMaxSize().padding(bottom=105.dp)) {
        Header("Search",c); OutlinedTextField(q,search,Modifier.fillMaxWidth(),placeholder={Text("Search name or number")},singleLine=true,shape=RoundedCornerShape(18.dp))
        LazyColumn { items(results){x-> Row(Modifier.fillMaxWidth().clickable{call(x.number)}.padding(13.dp)){Avatar(x.name);Column{Text(x.name);Text(x.number,fontSize=12.sp,color=c.onSurfaceVariant)}}}; items(recents.filter{it.name.contains(q,true)||it.number.contains(q)}){x-> Row(Modifier.fillMaxWidth().clickable{call(x.number)}.padding(13.dp)){Avatar(x.name);Column{Text(x.name);Text(x.number,fontSize=12.sp,color=c.onSurfaceVariant)}}} }
    }
}

@Composable private fun Header(title:String,c:ColorScheme){Column(Modifier.padding(top=18.dp,bottom=18.dp)){Text("OBSIDIAN CALL",fontSize=11.sp,letterSpacing=2.sp,color=c.primary);Text(title,fontSize=30.sp,fontWeight=FontWeight.Light);Text("Native Android dialer",fontSize=12.sp,color=c.onSurfaceVariant)}}
@Composable private fun Avatar(name:String){Box(Modifier.size(46.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),Alignment.Center){Text(name.firstOrNull()?.uppercase() ?: "?",color=MaterialTheme.colorScheme.onPrimaryContainer)}}
@Composable private fun NativeDock(active:Screen,on:(Screen)->Unit,mod:Modifier,c:ColorScheme){Row(mod.fillMaxWidth().height(86.dp).padding(horizontal=20.dp,vertical=8.dp).clip(RoundedCornerShape(44.dp)).background(c.surface.copy(.78f)),horizontalArrangement=Arrangement.SpaceEvenly,verticalAlignment=Alignment.CenterVertically){listOf(Screen.Dialpad to Icons.Default.Dialpad,Screen.Recents to Icons.Default.History,Screen.Contacts to Icons.Default.Contacts,Screen.Search to Icons.Default.Search).forEach{(s,i)->IconButton(onClick={on(s)}){Icon(i,s.name,tint=if(active==s)c.primary else c.onSurfaceVariant)}}}}

@Composable private fun SettingsSheet(close:()->Unit,c:ColorScheme){var privateBlock by remember{mutableStateOf(true)};var unknown by remember{mutableStateOf(false)};var prefix by remember{mutableStateOf(true)};Column(Modifier.fillMaxSize().background(c.background).padding(24.dp)){Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){Text("Settings",fontSize=30.sp,fontWeight=FontWeight.Light);TextButton(onClick=close){Text("Done")}};Text("CALL BLOCKING & SCREENING",color=c.primary,fontSize=11.sp,modifier=Modifier.padding(top=25.dp));Setting("Block Private & Unknown ID","Reject hidden caller IDs",privateBlock){privateBlock=!privateBlock};Setting("Block Unsaved Numbers","Allow saved contacts only",unknown){unknown=!unknown};Setting("Block Prefix (+882)","Reject selected prefixes",prefix){prefix=!prefix};Text("APPEARANCE & PERFORMANCE",color=c.primary,fontSize=11.sp,modifier=Modifier.padding(top=25.dp));Text("Theme follows Android system settings automatically.",color=c.onSurfaceVariant,fontSize=13.sp,modifier=Modifier.padding(vertical=15.dp))}}
@Composable private fun Setting(title:String,sub:String,value:Boolean,toggle:()->Unit){Row(Modifier.fillMaxWidth().padding(vertical=12.dp),verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){Text(title);Text(sub,fontSize=12.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)}; Switch(checked=value,onCheckedChange={toggle()})}}

private fun has(c:Context,p:String)=ContextCompat.checkSelfPermission(c,p)==PackageManager.PERMISSION_GRANTED
private fun readContacts(c:Context):List<PhoneContact>{val out=mutableListOf<PhoneContact>();c.contentResolver.query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI,arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,ContactsContract.CommonDataKinds.Phone.NUMBER),null,null,ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME+" ASC")?.use{x->while(x.moveToNext()&&out.size<500)out.add(PhoneContact(x.getString(0).orEmpty().ifBlank{"Unknown"},x.getString(1).orEmpty()))};return out.distinctBy{it.number}}
private fun readRecents(c:Context):List<RecentCall>{val out=mutableListOf<RecentCall>();c.contentResolver.query(CallLog.Calls.CONTENT_URI,arrayOf(CallLog.Calls.CACHED_NAME,CallLog.Calls.NUMBER,CallLog.Calls.TYPE,CallLog.Calls.DATE),null,null,CallLog.Calls.DATE+" DESC")?.use{x->while(x.moveToNext()&&out.size<200){val type=when(x.getInt(2)){CallLog.Calls.INCOMING_TYPE->"Incoming";CallLog.Calls.MISSED_TYPE->"Missed";else->"Outgoing"};out.add(RecentCall(x.getString(0).orEmpty().ifBlank{x.getString(1)},x.getString(1),type,x.getLong(3)))}};return out}
