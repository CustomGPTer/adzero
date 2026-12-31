// SPDX-License-Identifier: GPL-3.0-only
// AdZero – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.adzero

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.sin
import androidx.core.graphics.drawable.toBitmap
import androidx.core.graphics.toColorInt

internal data class AzColors(val background:Color,val surface:Color,val outline:Color,val text:Color,val muted:Color,val accent:Color,val soft:Color,val dark:Boolean)
internal data class HomeUi(val status:String=Str.t(R.string.widget_off),val subtitle:String=Str.t(R.string.enable_protection_to_start_filtering),val button:String=Str.t(R.string.enable_protection),val active:Boolean=false,val local:Boolean=true,val blocked:String="0",val forwarded:String="0",val profile:String="Balanced",val provider:String="Cloudflare",val transport:String="DoH",val readiness:String=Str.t(R.string.loading_rules),val backupApproved:Boolean=false,val animate:Boolean=true)
internal sealed class FormRow {
    data class Progress(val value:Float?):FormRow()
    data class Action(val title:String,val subtitle:String?,val onClick:()->Unit):FormRow()
    data class Toggle(val title:String,val subtitle:String,val checked:Boolean,val onChange:(Boolean)->Unit):FormRow()
    data class Copy(val text:String):FormRow()
    data class Button(val text:String,val primary:Boolean,val onClick:()->Unit):FormRow()
    data class Accents(val colors:List<String>,val selected:String,val onSelect:(String)->Unit):FormRow()
}
internal data class FormSection(val title:String,val description:String?,val rows:List<FormRow>,val warning:Boolean=false)
internal class FormSectionBuilder {val rows=mutableListOf<FormRow>();fun action(title:String,sub:String?=null,click:()->Unit){rows+=FormRow.Action(title,sub,click)};fun toggle(title:String,sub:String,checked:Boolean,change:(Boolean)->Unit){rows+=FormRow.Toggle(title,sub,checked,change)};fun progress(value:Float?){rows+=FormRow.Progress(value)};fun copy(text:String){rows+=FormRow.Copy(text)};fun button(text:String,primary:Boolean=true,click:()->Unit){rows+=FormRow.Button(text,primary,click)};fun accents(colors:List<String>,selected:String,select:(String)->Unit){rows+=FormRow.Accents(colors,selected,select)}}
internal data class AzApp(val name:String,val pkg:String,val system:Boolean)
internal data class ActivityUi(val total:Stats.Count=Stats.Count(0,0,0),val periods:Map<Int,Stats.Count> = emptyMap(),val categories:Map<String,Long> = emptyMap(),val days:List<Stats.Day> = emptyList(),val entries:List<Stats.Entry> = emptyList(),val loaded:Boolean=false)

@Composable internal fun AdZeroShell(colors:AzColors,selected:Int,onTab:(Int)->Unit,content:@Composable ()->Unit){
    val scheme=if(colors.dark)darkColorScheme(primary=colors.accent,background=colors.background,surface=colors.surface,onSurface=colors.text,onBackground=colors.text)else lightColorScheme(primary=colors.accent,background=colors.background,surface=colors.surface,onSurface=colors.text,onBackground=colors.text)
    MaterialTheme(colorScheme=scheme){
        Column(Modifier.fillMaxSize().background(colors.background)){
            Box(Modifier.weight(1f).fillMaxWidth()){content()}
            Box(Modifier.fillMaxWidth().height(1.dp).background(colors.outline))
            Row(Modifier.fillMaxWidth().height(if(androidx.compose.ui.platform.LocalDensity.current.fontScale>1.3f)96.dp else 70.dp).background(colors.surface).padding(horizontal=3.dp),verticalAlignment=Alignment.CenterVertically){
                listOf(Str.t(R.string.tab_home),Str.t(R.string.tab_apps),Str.t(R.string.tab_filters),Str.t(R.string.tab_activity),Str.t(R.string.tab_settings)).forEachIndexed{index,name->val active=selected==index;val tone=if(active)colors.accent else colors.muted
                    Column(Modifier.weight(1f).fillMaxHeight().semantics{this.selected=active}.clickable(role=Role.Tab){onTab(index)}.padding(vertical=5.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
                        Box(Modifier.size(53.dp,32.dp).clip(RoundedCornerShape(22.dp)).background(if(active)colors.soft else Color.Transparent),contentAlignment=Alignment.Center){NavSymbol(index,tone,Modifier.size(23.dp))}
                        Spacer(Modifier.height(4.dp));Text(name,color=tone,fontSize=12.sp,fontWeight=if(active)FontWeight.SemiBold else FontWeight.Normal,maxLines=2,textAlign=TextAlign.Center)
                    }
                }
            }
        }
    }
}

@Composable private fun NavSymbol(index:Int,tone:Color,modifier:Modifier){Canvas(modifier){val w=size.width/24f;val h=size.height/24f;val p:(Float,Float)->Offset={x,y->Offset(x*w,y*h)};val stroke=2.1f*w
    when(index){
        0->{val q=Path().apply{moveTo(3*w,10*h);lineTo(12*w,2*h);lineTo(21*w,10*h);lineTo(21*w,21*h);lineTo(15*w,21*h);lineTo(15*w,13*h);lineTo(9*w,13*h);lineTo(9*w,21*h);lineTo(3*w,21*h);close()};drawPath(q,tone,style=Stroke(stroke))}
        1->for(i in 0..1)for(j in 0..1)drawRoundRect(tone,p(3f+i*10,3f+j*10),Size(7*w,7*h),androidx.compose.ui.geometry.CornerRadius(w*1.5f))
        2->{val q=Path().apply{moveTo(2*w,4*h);lineTo(22*w,4*h);lineTo(15*w,13*h);lineTo(15*w,20*h);lineTo(9*w,17*h);lineTo(9*w,13*h);close()};drawPath(q,tone,style=Stroke(stroke))}
        3->{drawLine(tone,p(3f,21f),p(21f,21f),stroke,StrokeCap.Round);for((x,y)in listOf(5f to 11f,12f to 4f,19f to 8f))drawLine(tone,p(x,18f),p(x,y),stroke,StrokeCap.Round)}
        else->{drawCircle(tone,6.5f*w,p(12f,12f),style=Stroke(stroke));drawCircle(tone,2.5f*w,p(12f,12f),style=Stroke(stroke));for(i in 0..7){val a=i*Math.PI/4;drawLine(tone,p((12+7*cos(a)).toFloat(),(12+7*sin(a)).toFloat()),p((12+10*cos(a)).toFloat(),(12+10*sin(a)).toFloat()),stroke,StrokeCap.Round)}}
    }
}}

@Composable private fun warningTone(colors:AzColors)=if(colors.dark)Color(0xFFFFC66D)else Color(0xFF835000)
@Composable private fun AzPanel(colors:AzColors,warning:Boolean=false,content:@Composable ColumnScope.()->Unit){Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(if(warning)if(colors.dark)Color(0xFF292336)else Color(0xFFFFF3DF)else colors.surface).border(if(warning)2.dp else 1.dp,if(warning)warningTone(colors)else colors.outline,RoundedCornerShape(22.dp)).padding(17.dp),content=content)}
@Composable private fun AzButton(text:String,colors:AzColors,primary:Boolean=true,action:()->Unit){val shape=RoundedCornerShape(17.dp);Box(Modifier.fillMaxWidth().heightIn(min=49.dp).clip(shape).then(if(primary)Modifier.background(Brush.horizontalGradient(listOf(Color(0xFF13C7F1),Color(0xFF04D6A3))))else Modifier.background(colors.soft).border(1.dp,colors.accent,shape)).clickable(role=Role.Button,onClick=action).padding(12.dp),contentAlignment=Alignment.Center){Text(text,color=if(primary)Color(0xFF031C22)else colors.accent,fontSize=15.sp,fontWeight=FontWeight.Bold,textAlign=TextAlign.Center)}}

@Composable internal fun AdZeroDashboard(colors:AzColors,ui:HomeUi,onToggle:()->Unit,onPause:()->Unit,onActivity:()->Unit,onSettings:()->Unit,onFilters:()->Unit,onSwitchLocal:()->Unit,onMissedAds:()->Unit,onHealth:()->Unit){
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal=19.dp,vertical=15.dp),verticalArrangement=Arrangement.spacedBy(13.dp)){
        Column{Text("AdZero",color=colors.text,fontSize=34.sp,fontWeight=FontWeight.Bold);Spacer(Modifier.height(4.dp));Text(if(ui.local)Str.t(R.string.privacy_by_design_on_device_protection)else Str.t(R.string.privacy_by_design_android_private_dns),color=colors.muted,fontSize=13.sp)}
        if(!ui.local)AzPanel(colors,warning=true){Text(Str.t(R.string.limited_protection_local_rules_inactive),color=warningTone(colors),fontSize=18.sp,fontWeight=FontWeight.Bold);Spacer(Modifier.height(8.dp));Text(Words.show(ModeGuidance.PRIVATE_WARNING),color=colors.text,fontSize=14.sp);Spacer(Modifier.height(12.dp));AzButton(Str.t(R.string.switch_to_local_vpn_recommended),colors,true,onSwitchLocal);Spacer(Modifier.height(8.dp));Text(Str.t(R.string.switching_does_not_start_the_vpn),color=colors.muted,fontSize=12.sp)}
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Brush.linearGradient(listOf(colors.surface,colors.soft))).border(1.dp,Color(0xFF165D63),RoundedCornerShape(24.dp)).padding(17.dp),horizontalAlignment=Alignment.CenterHorizontally){
            ShieldArtwork(colors,ui.active,ui.animate,Modifier.fillMaxWidth().height(178.dp));Text(ui.status,color=colors.text,fontSize=25.sp,fontWeight=FontWeight.Bold,textAlign=TextAlign.Center);Spacer(Modifier.height(7.dp));Text(ui.subtitle,color=colors.muted,fontSize=13.sp,textAlign=TextAlign.Center);Spacer(Modifier.height(19.dp));AzButton(ui.button,colors,action=onToggle);if(ui.local){Spacer(Modifier.height(10.dp));AzButton(Str.t(R.string.pause_resume),colors,false,onPause)}
        }
        AzPanel(colors){Text(if(ui.local)Str.t(R.string.todays_protection)else Str.t(R.string.historical_local_vpn_counts_today),color=colors.text,fontSize=17.sp,fontWeight=FontWeight.Bold);Text(if(ui.local)Str.t(R.string.counts_dns_requests_not_individual_adverts)else Str.t(R.string.private_dns_activity_cannot_be_observed),color=colors.muted,fontSize=13.sp);Spacer(Modifier.height(14.dp));Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(18.dp)){Column(Modifier.weight(1f)){Text(ui.blocked,color=colors.accent,fontSize=27.sp,fontWeight=FontWeight.Bold);Text(Str.t(R.string.blocked),color=colors.muted,fontSize=13.sp)};Column(Modifier.weight(1f)){Text(ui.forwarded,color=colors.text,fontSize=27.sp,fontWeight=FontWeight.Bold);Text(Str.t(R.string.forwarded),color=colors.muted,fontSize=13.sp)}};Spacer(Modifier.height(14.dp));AzButton(Str.t(R.string.view_activity),colors,false,onActivity)}
        AzPanel(colors){Text(Str.t(R.string.current_configuration),color=colors.text,fontSize=17.sp,fontWeight=FontWeight.Bold);Spacer(Modifier.height(11.dp));Text(if(ui.local)Str.f(R.string.local_vpn, Words.show(ui.profile))else Str.t(R.string.private_dns_provider_rules_only),color=colors.accent,fontSize=16.sp,fontWeight=FontWeight.SemiBold,modifier=Modifier.fillMaxWidth().clickable(onClick=onSettings));Text("${ui.provider} · ${ui.transport}",color=colors.muted,fontSize=12.sp);Spacer(Modifier.height(10.dp));Text(ui.readiness,color=colors.text,fontSize=13.sp,modifier=Modifier.fillMaxWidth().clickable(onClick=onFilters));if(ui.local&&!ui.backupApproved){Spacer(Modifier.height(8.dp));Text(Str.t(R.string.backup_dns_has_not_been_approved),color=colors.muted,fontSize=12.sp,modifier=Modifier.fillMaxWidth().clickable(onClick=onSettings))}}
        AzPanel(colors){Text(Str.t(R.string.protection_health_check),color=colors.text,fontSize=17.sp,fontWeight=FontWeight.Bold);Spacer(Modifier.height(6.dp));Text(Str.t(R.string.check_the_loaded_rule_set_resolver),color=colors.muted,fontSize=13.sp);Spacer(Modifier.height(12.dp));AzButton(Str.t(R.string.open_health_check),colors,false,onHealth)}
        AzPanel(colors){Text(Str.t(R.string.still_seeing_adverts),color=colors.text,fontSize=17.sp,fontWeight=FontWeight.Bold);Spacer(Modifier.height(6.dp));Text(Str.t(R.string.check_your_protection_mode_list_readiness),color=colors.muted,fontSize=13.sp);Spacer(Modifier.height(12.dp));AzButton(Str.t(R.string.troubleshoot_adverts),colors,false,onMissedAds)}
        AzPanel(colors){Text(Str.t(R.string.privacy_without_a_cloud),color=colors.accent,fontSize=16.sp,fontWeight=FontWeight.Bold);Spacer(Modifier.height(6.dp));Text(Str.t(R.string.no_accounts_advertising_or_telemetry_dns),color=colors.muted,fontSize=13.sp)}
        Spacer(Modifier.height(4.dp))
    }
}

@Composable private fun ShieldArtwork(colors:AzColors,active:Boolean,animate:Boolean,modifier:Modifier){
    val angleState=if(active&&animate){val transition=rememberInfiniteTransition(label="protection orbit");transition.animateFloat(0f,360f,infiniteRepeatable(tween(7500,easing=LinearEasing),RepeatMode.Restart),label="orbit")}else remember{mutableFloatStateOf(0f)}
    Box(modifier.semantics{contentDescription=if(active)Str.t(R.string.protection_active)else Str.t(R.string.protection_inactive)}.drawWithCache{
        val center=Offset(size.width/2,size.height/2);val radius=minOf(size.width,size.height)*.39f;val c=center;val r=radius;val tone=if(active)colors.accent else colors.muted
        val gl=Brush.radialGradient(listOf(if(active)Color(0x5500D9C7)else Color(0x332D5A92),Color.Transparent),center,r*1.3f)
        val shield=Path().apply{moveTo(c.x,c.y-r*.61f);lineTo(c.x+r*.49f,c.y-r*.40f);lineTo(c.x+r*.43f,c.y+r*.14f);quadraticTo(c.x+r*.37f,c.y+r*.43f,c.x,c.y+r*.63f);quadraticTo(c.x-r*.37f,c.y+r*.43f,c.x-r*.43f,c.y+r*.14f);lineTo(c.x-r*.49f,c.y-r*.40f);close()}
        val check=Path().apply{moveTo(c.x-r*.17f,c.y);lineTo(c.x-r*.035f,c.y+r*.14f);lineTo(c.x+r*.20f,c.y-r*.16f)}
        val film=Brush.linearGradient(listOf(colors.soft,colors.surface));val stroke=Stroke(2.5.dp.toPx(),cap=StrokeCap.Round)
        onDrawBehind{val angle=angleState.value;drawCircle(gl,r*1.3f,c);drawCircle(colors.outline,r,c,style=Stroke(1.dp.toPx()));drawCircle(colors.outline,r*.77f,c,style=Stroke(1.dp.toPx()));val top=Offset(c.x-r,c.y-r);val dim=Size(r*2,r*2);drawArc(tone,angle,85f,false,top,dim,style=Stroke(3.dp.toPx(),cap=StrokeCap.Round));drawArc(tone,angle+180f,42f,false,top,dim,style=Stroke(3.dp.toPx(),cap=StrokeCap.Round));drawPath(shield,film);drawPath(shield,tone,style=stroke);if(active)drawPath(check,tone,style=Stroke(4.dp.toPx(),cap=StrokeCap.Round))else{drawOval(tone,Offset(c.x-r*.16f,c.y-r*.23f),Size(r*.32f,r*.46f),style=Stroke(4.dp.toPx()));drawLine(tone,Offset(c.x-r*.14f,c.y+r*.16f),Offset(c.x+r*.14f,c.y-r*.16f),4.dp.toPx(),StrokeCap.Round)}}
    })
}

@Composable private fun AzHeading(title:String,subtitle:String,colors:AzColors){Column{Text(title,color=colors.text,fontSize=32.sp,fontWeight=FontWeight.Bold);Spacer(Modifier.height(5.dp));Text(subtitle,color=colors.muted,fontSize=13.sp)}}
@Composable private fun AzSwitch(checked:Boolean,colors:AzColors,enabled:Boolean=true,label:String="",onChange:(Boolean)->Unit){Switch(modifier=Modifier.semantics{contentDescription=label},checked=checked,enabled=enabled,onCheckedChange=onChange,colors=SwitchDefaults.colors(checkedThumbColor=Color(0xFF031C22),checkedTrackColor=colors.accent,uncheckedThumbColor=colors.muted,uncheckedTrackColor=colors.outline))}
@Composable internal fun AdZeroForm(colors:AzColors,title:String,subtitle:String,sections:List<FormSection>){LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(horizontal=19.dp,vertical=15.dp),verticalArrangement=Arrangement.spacedBy(13.dp)){
    item{AzHeading(title,subtitle,colors)}
    items(sections,key={it.title}){section->AzPanel(colors,section.warning){Text(section.title,color=if(section.warning)warningTone(colors)else colors.text,fontSize=17.sp,fontWeight=FontWeight.Bold);section.description?.let{Spacer(Modifier.height(5.dp));Text(it,color=if(section.warning)colors.text else colors.muted,fontSize=13.sp)};Spacer(Modifier.height(10.dp));section.rows.forEach{row->when(row){
        is FormRow.Action->Row(Modifier.fillMaxWidth().clickable(role=Role.Button,onClick=row.onClick).padding(vertical=12.dp),verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){Text(row.title,color=colors.accent,fontSize=15.sp,fontWeight=FontWeight.SemiBold);row.subtitle?.let{Spacer(Modifier.height(4.dp));Text(it,color=colors.muted,fontSize=12.sp)}};Text("›",color=colors.muted,fontSize=23.sp)}
        is FormRow.Toggle->Row(Modifier.fillMaxWidth().padding(vertical=7.dp),verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f).padding(end=10.dp)){Text(row.title,color=colors.text,fontSize=15.sp,fontWeight=FontWeight.SemiBold);Spacer(Modifier.height(4.dp));Text(row.subtitle,color=colors.muted,fontSize=12.sp)};AzSwitch(row.checked,colors,label=row.title,onChange=row.onChange)}
        is FormRow.Copy->{Text(row.text,color=colors.muted,fontSize=13.sp);Spacer(Modifier.height(8.dp))}
        is FormRow.Progress->{if(row.value==null)androidx.compose.material3.LinearProgressIndicator(modifier=Modifier.fillMaxWidth())else androidx.compose.material3.LinearProgressIndicator(progress={row.value.coerceIn(0f,1f)},modifier=Modifier.fillMaxWidth());Spacer(Modifier.height(10.dp))}
        is FormRow.Button->{AzButton(row.text,colors,row.primary,row.onClick);Spacer(Modifier.height(8.dp))}
        is FormRow.Accents->{Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){row.colors.forEach{s->val tone=Color(s.toColorInt());Box(Modifier.size(43.dp).clip(RoundedCornerShape(24.dp)).background(Brush.linearGradient(listOf(tone,Color(0xFF226492)))).border(if(s==row.selected)2.dp else 0.dp,colors.text,RoundedCornerShape(24.dp)).semantics{contentDescription=Str.f(R.string.accent, s)}.clickable(role=Role.Button){row.onSelect(s)})}};Spacer(Modifier.height(12.dp))}
    }}}}
    item{Spacer(Modifier.height(4.dp))}
}}

@Composable internal fun AdZeroApps(colors:AzColors,apps:List<AzApp>,loaded:Boolean,excluded:Set<String>,privateDns:Boolean,search:String,kind:String,onSearch:(String)->Unit,onKind:(String)->Unit,onToggle:(AzApp,Boolean)->Unit){val context=LocalContext.current;val filtered=remember(apps,search,kind){apps.filter{(kind=="All"||it.system==(kind=="System"))&&(it.name.contains(search,true)||it.pkg.contains(search,true))}};LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(horizontal=19.dp,vertical=15.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
    item{AzHeading(Str.t(R.string.apps),Str.t(R.string.choose_which_apps_use_adzeros_local),colors)}
    item{Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){listOf("User" to R.string.apps_user,"System" to R.string.apps_system,"All" to R.string.apps_all).forEach{(v,name)->FilterChip(selected=kind==v,onClick={onKind(v)},label={Text(Str.t(name))},modifier=Modifier.weight(1f))}}}
    item{OutlinedTextField(value=search,onValueChange=onSearch,placeholder={Text(Str.t(R.string.search_apps))},singleLine=true,modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(18.dp))}
    item{AzPanel(colors){Text(if(privateDns)Str.t(R.string.local_vpn_only)else Str.t(R.string.allow_an_app_through),color=colors.accent,fontWeight=FontWeight.SemiBold,fontSize=15.sp);Spacer(Modifier.height(5.dp));Text(if(privateDns)Str.t(R.string.individual_exclusions_are_unavailable_in_private)else Str.t(R.string.disable_filtering_for_an_app_if),color=colors.muted,fontSize=12.sp)}}
    item{Text(if(!loaded)Str.t(R.string.loading_installed_applications)else Str.f(R.string.applications, filtered.size),fontSize=13.sp,color=colors.muted)}
    items(filtered,key={it.pkg}){app->AzPanel(colors){Row(verticalAlignment=Alignment.CenterVertically){val icon=remember(app.pkg){runCatching{context.packageManager.getApplicationIcon(app.pkg).toBitmap(96,96).asImageBitmap()}.getOrNull()};if(icon!=null)Image(icon,contentDescription=null,modifier=Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)))else Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(colors.soft),contentAlignment=Alignment.Center){Text(app.name.take(1),color=colors.accent,fontWeight=FontWeight.Bold)};Spacer(Modifier.width(12.dp));Column(Modifier.weight(1f)){Text(app.name,color=colors.text,fontWeight=FontWeight.SemiBold,fontSize=16.sp);Spacer(Modifier.height(5.dp));Text(app.pkg,color=colors.muted,fontSize=11.sp)};AzSwitch(app.pkg !in excluded,colors,enabled=!privateDns,label=Str.f(R.string.filter, app.name)){onToggle(app,it)}}}}
}}

private fun number(v:Long)=Words.number(v)
@Composable internal fun AdZeroActivity(colors:AzColors,ui:ActivityUi,query:String,kind:String,historyEnabled:Boolean,privateDns:Boolean,onQuery:(String)->Unit,onKind:(String)->Unit,onItem:(Stats.Entry)->Unit){LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(horizontal=19.dp,vertical=15.dp),verticalArrangement=Arrangement.spacedBy(11.dp)){
    item{AzHeading(Str.t(R.string.activity),if(privateDns)Str.t(R.string.historical_local_vpn_statistics_system_private)else Str.t(R.string.live_local_vpn_updates_all_history),colors)}
    item{AzPanel(colors){Text(if(privateDns)Str.t(R.string.historical_local_vpn_overview)else Str.t(R.string.lifetime_overview),color=colors.text,fontWeight=FontWeight.Bold,fontSize=17.sp);Spacer(Modifier.height(11.dp));Text(number(ui.total.blocked),fontSize=34.sp,color=colors.accent,fontWeight=FontWeight.Bold);Text(Str.t(R.string.blocked_dns_requests),color=colors.muted,fontSize=13.sp);Spacer(Modifier.height(9.dp));Text(Str.f(R.string.forwarded_errors, number(ui.total.allowed), number(ui.total.errors)),color=colors.muted,fontSize=13.sp)}}
    item{AzPanel(colors){Text(Str.t(R.string.protection_over_time),fontSize=17.sp,fontWeight=FontWeight.Bold,color=colors.text);Spacer(Modifier.height(12.dp));listOf(1 to Str.t(R.string.widget_today),7 to Str.t(R.string.widget_week),30 to Str.t(R.string.last_30_days)).forEach{(period,title)->val count=ui.periods[period]?:Stats.Count(0,0,0);val total=count.blocked+count.allowed+count.errors;val fraction=ProtectionMetrics.fraction(count.blocked,count.allowed,count.errors);Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text(title,color=colors.text,fontWeight=FontWeight.SemiBold,fontSize=14.sp);Text(Str.f(R.string.percent,(fraction*100).toInt()),color=colors.accent,fontWeight=FontWeight.Bold,fontSize=14.sp)};Text(Str.f(R.string.blocked_requests_errors, number(count.blocked), number(total), number(count.errors)),color=colors.muted,fontSize=12.sp);Spacer(Modifier.height(7.dp));Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(6.dp)).background(colors.outline)){Box(Modifier.fillMaxWidth(fraction.coerceIn(0f,1f)).fillMaxHeight().background(colors.accent))};Spacer(Modifier.height(12.dp))}}}
    item{AzPanel(colors){Text(Str.t(R.string.blocked_by_category),fontSize=17.sp,fontWeight=FontWeight.Bold,color=colors.text);Spacer(Modifier.height(5.dp));Text(Str.t(R.string.source_based_classification_mixed_lists_are),color=colors.muted,fontSize=12.sp);Spacer(Modifier.height(10.dp));Rules.categories.forEach{name->Row(Modifier.fillMaxWidth().padding(vertical=6.dp),horizontalArrangement=Arrangement.SpaceBetween){Text(Words.show(name),color=colors.text,fontSize=14.sp);Text(number(ui.categories[name]?:0),color=colors.accent,fontWeight=FontWeight.Bold,fontSize=14.sp)}}}}
    item{AzPanel(colors){Text(Str.t(R.string.widget_week),fontSize=17.sp,fontWeight=FontWeight.Bold,color=colors.text);Spacer(Modifier.height(5.dp));Text(Str.t(R.string.blocked_and_forwarded_dns_requests),color=colors.muted,fontSize=12.sp);Spacer(Modifier.height(12.dp));val max=(ui.days.maxOfOrNull{it.blocked+it.allowed}?:0).coerceAtLeast(1).toFloat();Row(Modifier.fillMaxWidth().height(125.dp),verticalAlignment=Alignment.Bottom,horizontalArrangement=Arrangement.spacedBy(7.dp)){for(i in 0..6){val day=java.time.LocalDate.now().minusDays((6-i).toLong());val count=ui.days.firstOrNull{it.name==day.toString()};Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally){Box(Modifier.height(99.dp).fillMaxWidth(.7f).clip(RoundedCornerShape(6.dp)).background(colors.outline),contentAlignment=Alignment.BottomCenter){Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.Bottom){Box(Modifier.fillMaxWidth().height(((count?.blocked?:0)/max*99).dp).background(colors.accent));Box(Modifier.fillMaxWidth().height(((count?.allowed?:0)/max*99).dp).background(colors.muted))}};Text(Words.day(day.dayOfWeek),fontSize=10.sp,color=colors.muted)}}}}}
    item{AzPanel(colors){Text(Str.t(R.string.query_history),fontSize=17.sp,color=colors.text,fontWeight=FontWeight.Bold);Spacer(Modifier.height(4.dp));Text(Str.t(R.string.most_recent_250_matches_refreshed_automatically),color=colors.muted,fontSize=12.sp);Spacer(Modifier.height(8.dp));OutlinedTextField(value=query,onValueChange=onQuery,placeholder={Text(Str.t(R.string.search_domains))},singleLine=true,modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(16.dp));Spacer(Modifier.height(6.dp));Column(Modifier.fillMaxWidth()){for(group in listOf(listOf("All","Blocked"),listOf("Forwarded","Error"))){Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){group.forEach{v->FilterChip(selected=kind==v,onClick={onKind(v)},label={Text(when(v){"All"->Str.t(R.string.activity_all);"Blocked"->Str.t(R.string.activity_blocked);else->Words.show(v)},fontSize=12.sp)},modifier=Modifier.weight(1f))}}}};if(!historyEnabled)Text(Str.t(R.string.history_is_disabled),color=colors.muted,fontSize=13.sp)else if(!ui.loaded)Text(Str.t(R.string.loading_activity),color=colors.muted,fontSize=13.sp)else if(ui.entries.isEmpty())Text(Str.t(R.string.no_matching_requests_yet),color=colors.muted,fontSize=13.sp);if(privateDns)Text(Str.t(R.string.private_dns_mode_does_not_expose),color=colors.muted,fontSize=12.sp)}}
    if(historyEnabled)items(ui.entries){entry->Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(colors.surface).clickable{onItem(entry)}.padding(13.dp)){Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text(entry.domain,color=colors.text,fontWeight=FontWeight.SemiBold,fontSize=14.sp,modifier=Modifier.weight(1f));Text(if(entry.outcome=="Allowed")Str.t(R.string.forwarded)else Words.show(entry.outcome),color=if(entry.outcome=="Blocked")colors.accent else if(entry.outcome=="Error")Color(0xFFFF6686)else colors.muted,fontSize=12.sp,fontWeight=FontWeight.Bold)};Spacer(Modifier.height(5.dp));Text(Words.show(entry.category.ifBlank{entry.reason}),color=colors.muted,fontSize=12.sp);Text(Words.date(entry.time),color=colors.muted,fontSize=11.sp)}}
}}
