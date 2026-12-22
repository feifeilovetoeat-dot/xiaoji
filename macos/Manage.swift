import SwiftUI
import UniformTypeIdentifiers

struct Manage:View {
    @ObservedObject var lib:Library
    @Environment(\.dismiss) var dismiss
    @State private var name=""
    @State private var address=""
    @State private var first=true
    @State private var pending:Site?
    @State private var imported=[Site]()
    @State private var message=""
    @State private var failed=false
    @State private var busy=false
    @State private var job:Task<Void,Never>?
    @FocusState private var editing:Bool

    func feedback(_ msg:String,_ bad:Bool=false) {failed=bad;message=msg}
    func fill(_ s:Site) {
        name=s.name;address=s.api.absoluteString;feedback("")
    }
    func importFile() {
        let chooser=NSOpenPanel()
        chooser.allowedContentTypes=[.json,.plainText]
        chooser.allowsMultipleSelection=false
        chooser.prompt="选取"
        guard chooser.runModal() == .OK,let url=chooser.url else {return}
        do {
            let data=try Data(contentsOf:url,options:.mappedIfSafe)
            let list=try SourceInput.read(data).filter { s in !lib.sources.ordered.contains{$0.key==s.key} }
            guard let first=list.first else {feedback("文件里的接口都已添加。");return}
            imported=list
            fill(first)
            if list.count>1 {feedback("发现 \(list.count) 个新接口。请从下拉列表中选一个，再测试并添加。")}
        } catch {feedback(error.localizedDescription,true)}
    }
    func check() {
        guard !busy else {return}
        do {
            let input=try SourceInput.parse(address,name)
            try lib.sources.validate(input)
            feedback("正在检查影片列表和详情…")
            busy=true
            job=Task {
                defer {busy=false}
                do {
                    let (s,media)=try await SourceInput.probe(input)
                    try Task.checkCancellation()
                    try lib.sources.add(s,first:first)
                    imported.removeAll{$0.key==s.key}
                    name="";address=""
                    let count=s.categories.filter{$0>0}.count
                    let detail=media ? (count>0 ? "已匹配 \(count) 个分类。" : "未匹配分类，可搜索片名。") : "样片未提供支持的 HTTPS 视频直链。"
                    feedback("已添加「\(s.name)」。"+detail)
                } catch {
                    if !Task.isCancelled {feedback(error.localizedDescription,true)}
                }
            }
        } catch {feedback(error.localizedDescription,true)}
    }
    var form:some View {
        VStack(alignment:.leading,spacing:13) {
            HStack {
                Text("添加片源").font(.headline)
                Spacer()
                if !imported.isEmpty {
                    Menu("选择接口（\(imported.count)）"){
                        ForEach(imported,id:\.key){s in Button(s.name+" · "+s.host){fill(s)}}
                    }.fixedSize()
                }
                Button(action:importFile){Label("导入 JSON",systemImage:"square.and.arrow.down")}
            }
            TextField("接口地址，例如 https://example.com/api.php/provide/vod/",text:$address)
                .focused($editing).onSubmit{check()}.accessibilityLabel("接口地址")
            HStack(spacing:16) {
                TextField("名称（可选）",text:$name).onSubmit{check()}.accessibilityLabel("片源名称")
                Toggle("设为首选",isOn:$first).toggleStyle(.checkbox)
                Button(action:check){
                    Label("测试并添加",systemImage:"plus").frame(minWidth:104)
                }.buttonStyle(.borderedProminent).disabled(address.trimmingCharacters(in:.whitespacesAndNewlines).isEmpty)
            }
        }.disabled(busy).textFieldStyle(.roundedBorder).controlSize(.large)
    }
    func row(_ s:Site) -> some View {
        HStack(spacing:12) {
            Image(systemName:s.custom ? "link":"rectangle.stack")
                .foregroundStyle(.secondary).frame(width:32,height:32)
                .background(Color.white.opacity(0.06),in:RoundedRectangle(cornerRadius:8))
            VStack(alignment:.leading,spacing:4){
                Text(s.name).fontWeight(.semibold).lineLimit(1)
                Text((s.custom ? "自定义":"内置")+"  ·  "+s.host).font(.caption).foregroundStyle(.secondary).lineLimit(1)
            }
            Spacer()
            if lib.sources.preferred==s.id {
                Label("首选",systemImage:"checkmark.circle.fill").foregroundStyle(Color(red:1,green:0.37,blue:0.44))
            } else {
                Button("设为首选"){lib.sources.prioritize(s.id);feedback("已将「\(s.name)」设为首选。")}
            }
            if s.custom {
                Button(role:.destructive){pending=s}label:{Image(systemName:"trash")}.help("删除片源")
            }
        }.padding(.horizontal,14).frame(height:61)
            .background(Color.white.opacity(0.045),in:RoundedRectangle(cornerRadius:10))
    }
    var body:some View {
        VStack(alignment:.leading,spacing:16) {
            HStack {
                Image(systemName:"slider.horizontal.3").font(.title2).foregroundStyle(Color(red:1,green:0.28,blue:0.34))
                Text("片源管理").font(.title2.bold())
                Spacer()
                Button("完成"){dismiss()}.keyboardShortcut(.cancelAction).controlSize(.large)
            }
            VStack(alignment:.leading,spacing:10) {
                form
                HStack {
                    if busy {ProgressView().controlSize(.small)}
                    Text(message.isEmpty ? "支持 HTTPS 苹果 CMS 点播接口。请只添加可信来源，搜索词会发送到各片源。" : message)
                        .font(.system(size:12)).foregroundColor(failed ? .orange:message.isEmpty ? .secondary:.mint)
                        .lineLimit(2).help(message)
                }.frame(height:30,alignment:.leading)
            }.padding(16).background(Color.white.opacity(0.06),in:RoundedRectangle(cornerRadius:14))
            HStack {
                Text("我的片源 · \(lib.sources.ordered.count)").font(.headline)
                Spacer()
                Text("优先使用首选源，播放失败时自动尝试其他源").font(.caption).foregroundStyle(.secondary)
            }
            ScrollView {
                LazyVStack(spacing:7) {
                    ForEach(lib.sources.ordered){s in row(s)}
                }.padding(.trailing,3)
            }
        }.padding(24).frame(width:640,height:540)
            .background(Color(red:0.083,green:0.084,blue:0.105))
            .tint(Color(red:0.91,green:0.08,blue:0.17)).preferredColorScheme(.dark)
            .onAppear{editing=true}.onDisappear{job?.cancel()}
            .alert(item:$pending){s in Alert(title:Text("删除「\(s.name)」？"),message:Text("保留收藏和观看记录。"),
                primaryButton:.destructive(Text("删除")){lib.sources.remove(s.id);feedback("已删除该片源。")},
                secondaryButton:.cancel(Text("取消")))}
    }
}
