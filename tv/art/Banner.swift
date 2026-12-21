import AppKit
let b = NSBitmapImageRep(bitmapDataPlanes:nil, pixelsWide:320,pixelsHigh:180,bitsPerSample:8,samplesPerPixel:4,hasAlpha:true,isPlanar:false,colorSpaceName:.deviceRGB,bytesPerRow:0,bitsPerPixel:0)!
NSGraphicsContext.current=NSGraphicsContext(bitmapImageRep:b)
NSGradient(starting:NSColor(calibratedRed:0.16,green:0.066,blue:0.08,alpha:1),ending:NSColor(calibratedWhite:0.03,alpha:1))!.draw(in:NSRect(x:0,y:0,width:320,height:180),angle:15)
NSImage(contentsOfFile:"../shared/android/res/drawable-nodpi/calico.png")!.draw(in:NSRect(x:20,y:33,width:114,height:114))
func label(_ s:String,_ pt:CGFloat,_ x:Int,_ y:Int,_ c:NSColor,_ space:CGFloat){
(s as NSString).draw(at:NSPoint(x:x,y:y),withAttributes:[.font:NSFont(name:"PingFangSC-Semibold",size:pt) ?? NSFont.boldSystemFont(ofSize:pt),.foregroundColor:c,.kern:space])
}
label("小集影视",36,144,78,.white,0.8)
label("XIAOJI TV",14,147,57,NSColor(calibratedRed:1,green:0.23,blue:0.29,alpha:1),4.7)
try! b.representation(using:.png,properties:[:])!.write(to:URL(fileURLWithPath:"src/main/res/drawable-xhdpi/tv_banner.png"))
