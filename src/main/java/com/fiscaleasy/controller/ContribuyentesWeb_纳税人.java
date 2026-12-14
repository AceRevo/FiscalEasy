/*
 * 纳税人控制器 | Atiende las páginas de contribuyentes.
 *     1. 准备名单和编辑表单 | Prepara la lista y el formulario de edición.
 *     2. 把保存和删除交给服务层 | Delega las altas, los cambios y las bajas en el servicio.
 */

package com.fiscaleasy.controller;

import com.fiscaleasy.model.Contribuyente_纳税人;
import com.fiscaleasy.service.Contribuyentes_纳税人服务;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class ContribuyentesWeb_纳税人 {

    private static final String VISTA_CONTRIBUYENTES_名单视图 = "contribuyentes_纳税人";
    private static final String REDIRECT_CONTRIBUYENTES_名单跳转 = "redirect:/contribuyentes";
    private static final String ATTR_MENSAJE_提示属性 = "mensaje";

    private final Contribuyentes_纳税人服务 contribuyentes_纳税人服务;

    public ContribuyentesWeb_纳税人(Contribuyentes_纳税人服务 contribuyentes_纳税人服务) {
        this.contribuyentes_纳税人服务 = contribuyentes_纳税人服务;
    }

    // 进入首页 | Redirige al listado de contribuyentes.
    @GetMapping("/")
    public String inicio_进入首页() {
        return REDIRECT_CONTRIBUYENTES_名单跳转;
    }

    // 列出纳税人 | Carga los titulares para la tabla.
    @GetMapping("/contribuyentes")
    public String listarContribuyentes_列出纳税人(Model model_页面模型) {
        model_页面模型.addAttribute("contribuyentes", contribuyentes_纳税人服务.obtenerTodos_查询全部());
        return VISTA_CONTRIBUYENTES_名单视图;
    }

    // 回填纳税人 | Muestra el titular seleccionado en el formulario de edición.
    @GetMapping("/contribuyentes/editar")
    public String editarContribuyente_回填纳税人(@RequestParam("id") Long id_编号, Model model_页面模型) {
        contribuyentes_纳税人服务.obtenerPorId_按编号查询(id_编号).ifPresent(
                c_纳税人 -> model_页面模型.addAttribute("contribuyenteEditar", c_纳税人));
        return listarContribuyentes_列出纳税人(model_页面模型);
    }

    /*
     * 保存纳税人 | Recoge el formulario y distingue el alta de la modificación.
     *     1. 读取纳税人资料和可选编号 | Recoge la ficha y su identificador opcional.
     *     2. 把保存结果带回名单页面 | Devuelve al listado el resultado del guardado.
     */
    @PostMapping("/contribuyentes/guardar")
    public String guardarContribuyente_保存纳税人(@RequestParam(name = "id", required = false) Long id_编号,
            @RequestParam("nif") String nif_税号,
            @RequestParam("nombre") String nombre_名称,
            @RequestParam("actividad") String actividad_经营活动,
            @RequestParam(name = "regimenFiscal",
                    defaultValue = Contribuyente_纳税人.REGIMEN_GENERAL_一般税制) String regimenFiscal_税制,
            @RequestParam(name = "email", required = false) String email_邮箱,
            RedirectAttributes flash_跳转消息) {
        try {
            Contribuyente_纳税人 contribuyente_纳税人 = id_编号 != null
                    ? contribuyentes_纳税人服务.obtenerPorId_按编号查询(id_编号)
                            .orElseThrow(() -> new IllegalArgumentException("Contribuyente no encontrado."))
                    : new Contribuyente_纳税人();
            contribuyente_纳税人.setNif(nif_税号);
            contribuyente_纳税人.setNombre(nombre_名称);
            contribuyente_纳税人.setActividad(actividad_经营活动);
            contribuyente_纳税人.setRegimenFiscal(regimenFiscal_税制);
            contribuyente_纳税人.setEmail(email_邮箱);

            contribuyentes_纳税人服务.guardar_保存纳税人(contribuyente_纳税人);
            flash_跳转消息.addFlashAttribute(ATTR_MENSAJE_提示属性, "Contribuyente guardado correctamente.");
        } catch (IllegalArgumentException ex_异常) {
            flash_跳转消息.addFlashAttribute("error", ex_异常.getMessage());
        }
        return REDIRECT_CONTRIBUYENTES_名单跳转;
    }

    // 删除纳税人 | Solicita la baja mediante POST y vuelve al listado.
    @PostMapping("/contribuyentes/eliminar")
    public String eliminarContribuyente_删除纳税人(@RequestParam("id") Long id_编号, RedirectAttributes flash_跳转消息) {
        contribuyentes_纳税人服务.eliminar_删除记录(id_编号);
        flash_跳转消息.addFlashAttribute(ATTR_MENSAJE_提示属性, "Contribuyente eliminado.");
        return REDIRECT_CONTRIBUYENTES_名单跳转;
    }
}
