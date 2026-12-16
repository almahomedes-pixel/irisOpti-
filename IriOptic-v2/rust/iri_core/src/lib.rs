use jni::objects::{JClass, JString};
use jni::JNIEnv;
use std::{collections::BTreeSet, fs::File, io::Read, path::Path};
use zip::ZipArchive;

#[unsafe(no_mangle)]
pub extern "system" fn Java_io_sphynix_client_ui_RustBridge_nativeVersion<'local>(env: JNIEnv<'local>, _class: JClass<'local>) -> JString<'local> {
    env.new_string("IriCore Rust 0.3 — shaderpack diagnostics").expect("JNI string allocation")
}
#[unsafe(no_mangle)]
pub extern "system" fn Java_io_sphynix_client_ui_RustBridge_nativeInspectPack<'local>(mut env: JNIEnv<'local>, _class: JClass<'local>, path: JString<'local>) -> JString<'local> {
    let path: String = env.get_string(&path).map(|s| s.into()).unwrap_or_default();
    env.new_string(inspect_pack(Path::new(&path))).expect("JNI string allocation")
}
fn norm(s: &str) -> String { s.replace('\\', "/").trim_start_matches("./").to_ascii_lowercase() }
/// Las rutas con "/" inicial parten de la carpeta `shaders`; las demás, del archivo que incluye.
fn resolve_include(src: &str, include: &str) -> String {
    let inc = include.replace('\\', "/");
    let mut parts: Vec<&str> = src.split('/').collect();
    parts.pop();
    if inc.starts_with('/') {
        let keep = parts.iter().position(|s| *s == "shaders").map_or(0, |i| i + 1);
        parts.truncate(keep);
    }
    for seg in inc.split('/') {
        match seg { "" | "." => {} ".." => { parts.pop(); } _ => parts.push(seg) }
    }
    parts.join("/").to_ascii_lowercase()
}
fn inspect_pack(path: &Path) -> String {
    let file = match File::open(path) { Ok(f) => f, Err(e) => return format!("ERROR: no se puede abrir el pack: {e}") };
    let mut zip = match ZipArchive::new(file) { Ok(z) => z, Err(e) => return format!("ERROR: ZIP dañado o inválido: {e}") };
    let mut files=0usize; let mut glsl=0usize; let mut vertex=0usize; let mut fragment=0usize;
    let mut json=0usize; let mut bytes=0u64; let mut manifest=false; let mut names=BTreeSet::new();
    let mut versions=BTreeSet::new(); let mut programs=BTreeSet::new(); let mut includes:Vec<(String,String)>=Vec::new();
    let mut readable_text=0usize; let mut read_errors=Vec::new();
    for i in 0..zip.len() {
        let mut entry=match zip.by_index(i) { Ok(e)=>e, Err(e)=>{read_errors.push(format!("entrada #{i}: {e}"));continue;} };
        if entry.is_dir(){continue;}
        let name=norm(entry.name()); names.insert(name.clone()); files+=1; bytes=bytes.saturating_add(entry.size());
        if name.ends_with(".glsl"){glsl+=1;} if name.ends_with(".vsh")||name.ends_with(".vert"){vertex+=1;}
        if name.ends_with(".fsh")||name.ends_with(".frag"){fragment+=1;}
        if name.ends_with(".json"){json+=1;if name.ends_with("manifest.json"){manifest=true;}}
        let candidate=name.ends_with(".glsl")||name.ends_with(".vsh")||name.ends_with(".fsh")||name.ends_with(".vert")||name.ends_with(".frag")||name.ends_with(".json")||name.ends_with(".properties");
        if candidate && entry.size()<=2*1024*1024 {
            let mut buf=Vec::new();
            if entry.read_to_end(&mut buf).is_ok() {
                if let Ok(text)=String::from_utf8(buf) { readable_text+=1;
                    for line in text.lines() { let t=line.trim();
                        if t.starts_with("#version"){versions.insert(t.to_string());}
                        if t.starts_with("#include"){if let Some(a)=t.find('"'){if let Some(b)=t[a+1..].find('"'){includes.push((name.clone(),t[a+1..a+1+b].to_string()));}}}
                        if t.contains("program.")||t.contains("\"program\""){programs.insert(t.chars().take(180).collect::<String>());}
                    }
                }
            } else {read_errors.push(format!("no se pudo leer {name}"));}
        }
    }
    let roots:BTreeSet<String>=names.iter().map(|n|n.split('/').next().unwrap_or(n).to_string()).collect();
    let extra_root=roots.len()==1&&names.iter().any(|n|n.contains('/'))&&!names.iter().any(|n|n.starts_with("shaders/")||n=="manifest.json");
    let missing:BTreeSet<String>=includes.iter().filter_map(|(src,inc)|{let resolved=resolve_include(src,inc);if names.contains(&resolved){None}else{Some(format!("{src} -> {inc}"))}}).collect();
    let java_shader=vertex>0||fragment>0||glsl>0; let mut issues=Vec::new();
    if extra_root{issues.push("posible carpeta raíz extra al empaquetar".to_string());}
    if !missing.is_empty(){issues.push(format!("{} include(s) no encontrados",missing.len()));}
    if !java_shader{issues.push("no se detectaron extensiones típicas de shader Java".to_string());}
    if !read_errors.is_empty(){issues.push(format!("{} archivo(s) no se pudieron revisar",read_errors.len()));}
    let status=if !java_shader{"NO_PARECE_SHADER_JAVA"}else if issues.is_empty(){"SE_VE_COMPLETO"}else{"TIENE_PROBLEMAS"};
    format!("status={status}\nfiles={files}\nsize_mib={:.2}\nglsl={glsl}\nvertex={vertex}\nfragment={fragment}\njson={json}\nmanifest={manifest}\ntext_scanned={readable_text}\nglsl_versions={}\nprogram_hints={}\nmissing_includes={}\nissues={}\nread_errors={}\nNOTA: análisis estructural; no garantiza compatibilidad ni ejecución en Sphynix.",
      bytes as f64/1_048_576.0,versions.into_iter().collect::<Vec<_>>().join(" | "),programs.into_iter().take(20).collect::<Vec<_>>().join(" | "),missing.into_iter().collect::<Vec<_>>().join(" ; "),issues.join(" ; "),read_errors.join(" ; "))
}
